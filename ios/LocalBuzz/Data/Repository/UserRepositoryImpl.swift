import FirebaseAuth
import FirebaseFirestore
import Foundation

/// Mirrors Android's `UserRepositoryImpl`.
final class UserRepositoryImpl: UserRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let auth: () -> Auth

    // In-memory only, per process — deliberately not persisted, so a fresh
    // process always sends one lastActiveAt touch, then throttles. Trades a
    // little extra write on cold start for not needing a persistence
    // round-trip just to decide whether to write a single timestamp field.
    // "No more than once every several hours" (APP_SPEC.md) — 4 hours
    // comfortably satisfies that without needing a persisted timestamp.
    private static let lastActiveThrottle: TimeInterval = 4 * 60 * 60
    private var lastActiveUpdatedAt: Date?
    private let lastActiveLock = NSLock()

    init(
        firebaseAvailability: FirebaseAvailability,
        firestore: @escaping () -> Firestore = { Firestore.firestore() },
        auth: @escaping () -> Auth = { Auth.auth() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
        self.auth = auth
    }

    func getUserAccount(uid: String) async -> DomainResult<UserAccount> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.userDoc(uid)).getDocument()
            return try snapshot.data(as: UserAccountDto.self).toDomain()
        }
    }

    func observeUserAccount(uid: String) -> AsyncStream<DomainResult<UserAccount>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.userDoc(uid)).snapshotStream() {
                            continuation.yield(try snapshot.data(as: UserAccountDto.self).toDomain())
                        }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in task.cancel() }
            }
        }
    }

    func createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.userDoc(uid))
                .setData(userAccountCreateMap(email: email, displayName: displayName, photoUrl: photoUrl) as [String: Any])
        }
    }

    func updateUserAccountSelfService(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        onboardingComplete: Bool?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.userDoc(uid))
                .updateData(userAccountSelfServiceUpdateMap(
                    displayName: displayName, photoUrl: photoUrl, onboardingComplete: onboardingComplete, touchLastActive: true
                ))
        }
    }

    func provisionUserIfMissing(displayName: String?) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            guard let uid = self.auth().currentUser?.uid else {
                preconditionFailure("provisionUserIfMissing called without a signed-in user")
            }
            let email = self.auth().currentUser?.email
            let db = self.firestore()
            let userRef = db.document(FirestorePaths.userDoc(uid))
            let publicRef = db.document(FirestorePaths.publicProfileDoc(uid))

            try await Self.runTransaction(db) { transaction in
                // Both reads before either write — required within a transaction.
                let userSnapshot = try transaction.getDocument(userRef)
                let publicSnapshot = try transaction.getDocument(publicRef)

                if !userSnapshot.exists {
                    transaction.setData(
                        userAccountCreateMap(email: email, displayName: displayName, photoUrl: nil) as [String: Any],
                        forDocument: userRef
                    )
                }
                if !publicSnapshot.exists {
                    transaction.setData(
                        publicProfileCreateMap(displayName: displayName, photoUrl: nil) as [String: Any],
                        forDocument: publicRef
                    )
                }
                return nil
            }
        }
    }

    func updateLastActive(uid: String) async -> DomainResult<Void> {
        let now = Date()
        lastActiveLock.lock()
        let shouldThrottle = (lastActiveUpdatedAt.map { now.timeIntervalSince($0) < Self.lastActiveThrottle }) ?? false
        lastActiveLock.unlock()
        if shouldThrottle {
            return .success(())
        }
        let result: DomainResult<Void> = await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.userDoc(uid))
                .updateData(userAccountSelfServiceUpdateMap(touchLastActive: true))
        }
        if case .success = result {
            lastActiveLock.lock()
            lastActiveUpdatedAt = now
            lastActiveLock.unlock()
        }
        return result
    }

    func getPrivateProfile(uid: String) async -> DomainResult<PrivateProfile> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.privateProfileDoc(uid)).getDocument()
            return try snapshot.data(as: PrivateProfileDto.self).toDomain(uid: uid)
        }
    }

    func observePrivateProfile(uid: String) -> AsyncStream<DomainResult<PrivateProfile>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.privateProfileDoc(uid)).snapshotStream() {
                            continuation.yield(try snapshot.data(as: PrivateProfileDto.self).toDomain(uid: uid))
                        }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in task.cancel() }
            }
        }
    }

    func createPrivateProfile(uid: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.privateProfileDoc(uid)).setData(privateProfileCreateMap())
        }
    }

    func updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: [String],
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let updateMap = privateProfileUpdateMap(
                homeLocationLabel: homeLocationLabel, homeGeo: homeGeo, homeGeohash: homeGeohash,
                homeCity: homeCity, homeState: homeState, homeCountry: homeCountry, timezone: timezone,
                searchRadiusMiles: searchRadiusMiles, interests: interests,
                notificationPreferences: notificationPreferences, dateOfBirth: dateOfBirth, gender: gender
            )
            try await self.firestore().document(FirestorePaths.privateProfileDoc(uid)).updateData(updateMap as [String: Any])
        }
    }

    func completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: [String],
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let db = self.firestore()
            let privateRef = db.document(FirestorePaths.privateProfileDoc(uid))
            let publicRef = db.document(FirestorePaths.publicProfileDoc(uid))
            let userRef = db.document(FirestorePaths.userDoc(uid))

            try await Self.runTransaction(db) { transaction in
                // All reads must happen before any writes within a transaction.
                let privateSnapshot = try transaction.getDocument(privateRef)

                let privateFields = privateProfileUpdateMap(
                    homeLocationLabel: homeLocationLabel, homeGeo: homeGeo, homeGeohash: homeGeohash,
                    homeCity: homeCity, homeState: homeState, homeCountry: homeCountry, timezone: timezone,
                    searchRadiusMiles: searchRadiusMiles, interests: interests,
                    notificationPreferences: notificationPreferences, dateOfBirth: dateOfBirth, gender: gender
                )
                // Only include create-only fields the first time this
                // document is written — a merge-set re-including createdAt
                // on every retry would silently overwrite the original
                // creation time.
                var privateMap = privateFields
                if !privateSnapshot.exists {
                    privateMap["schemaVersion"] = PrivateProfileDto.currentSchemaVersion
                    privateMap["createdAt"] = FieldValue.serverTimestamp()
                    privateMap["recentLocationLabels"] = [String]()
                }

                transaction.setData(privateMap as [String: Any], forDocument: privateRef, merge: true)
                transaction.updateData(
                    publicProfileOnboardingCompletionMap(displayName: displayName, photoUrl: photoUrl, approximateAreaLabel: homeCity) as [String: Any],
                    forDocument: publicRef
                )
                transaction.updateData(
                    userAccountSelfServiceUpdateMap(displayName: displayName, photoUrl: photoUrl, onboardingComplete: true, touchLastActive: true),
                    forDocument: userRef
                )
                return nil
            }
        }
    }

    /// Bridges Firestore's completion-handler transaction API to
    /// `async`/`await` — the SDK has no native `async` overload for
    /// `runTransaction` as of the pinned 11.15.0 version; verify on first
    /// real build whether a newer async-native API exists and simplify if so.
    private static func runTransaction(_ db: Firestore, _ updateBlock: @escaping (Transaction) throws -> Any?) async throws {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            db.runTransaction({ transaction, errorPointer -> Any? in
                do {
                    return try updateBlock(transaction)
                } catch {
                    errorPointer?.pointee = error as NSError
                    return nil
                }
            }, completion: { _, error in
                if let error {
                    continuation.resume(throwing: error)
                } else {
                    continuation.resume(returning: ())
                }
            })
        }
    }
}
