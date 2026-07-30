import FirebaseFirestore
import Foundation

/// Mirrors Android's `AccountRepositoryImpl`.
final class AccountRepositoryImpl: AccountRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let userRepository: UserRepository
    private let publicProfileRepository: PublicProfileRepository

    init(
        firebaseAvailability: FirebaseAvailability,
        userRepository: UserRepository,
        publicProfileRepository: PublicProfileRepository,
        firestore: @escaping () -> Firestore = { Firestore.firestore() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.userRepository = userRepository
        self.publicProfileRepository = publicProfileRepository
        self.firestore = firestore
    }

    func observeAccountSummary(uid: String) -> AsyncStream<DomainResult<AccountSummary>> {
        AsyncStream { continuation in
            let task = Task {
                // Mirrors Android's `combine(userAccount, publicProfile)` —
                // Swift's `AsyncStream` has no built-in `combineLatest`, so
                // this re-derives the combined summary from the two
                // repositories' latest values each time either emits, using
                // two concurrent child tasks feeding a shared actor-isolated
                // pair of "latest" slots.
                actor Latest {
                    var user: DomainResult<UserAccount>?
                    var profile: DomainResult<PublicProfile>?
                    func setUser(_ value: DomainResult<UserAccount>) -> (DomainResult<UserAccount>, DomainResult<PublicProfile>?) {
                        user = value
                        return (value, profile)
                    }
                    func setProfile(_ value: DomainResult<PublicProfile>) -> (DomainResult<UserAccount>?, DomainResult<PublicProfile>) {
                        profile = value
                        return (user, value)
                    }
                }
                let latest = Latest()

                await withTaskGroup(of: Void.self) { group in
                    group.addTask {
                        for await userResult in self.userRepository.observeUserAccount(uid: uid) {
                            let (user, profile) = await latest.setUser(userResult)
                            continuation.yield(Self.combine(user: user, profile: profile))
                        }
                    }
                    group.addTask {
                        for await profileResult in self.publicProfileRepository.observePublicProfile(uid: uid) {
                            let (user, profile) = await latest.setProfile(profileResult)
                            continuation.yield(Self.combine(user: user, profile: profile))
                        }
                    }
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }

    private static func combine(user: DomainResult<UserAccount>?, profile: DomainResult<PublicProfile>?) -> DomainResult<AccountSummary> {
        guard let user else { return .failure(.unknown(message: nil)) }
        guard case let .success(userValue) = user else {
            if case let .failure(error) = user { return .failure(error) }
            return .failure(.unknown(message: nil))
        }
        let publicValue: PublicProfile? = {
            guard let profile, case let .success(value) = profile else { return nil }
            return value
        }()
        return .success(
            AccountSummary(
                uid: userValue.uid,
                displayName: publicValue?.displayName ?? userValue.displayName,
                photoUrl: publicValue?.photoUrl ?? userValue.photoUrl,
                bio: publicValue?.bio,
                approximateAreaLabel: publicValue?.approximateAreaLabel,
                supporterBadge: publicValue?.supporterBadge ?? false,
                roles: userValue.roles,
                isBusinessOwner: userValue.isBusinessOwner,
                accountStatus: userValue.accountStatus
            )
        )
    }

    func updatePublicProfileDetails(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?
    ) async -> DomainResult<Void> {
        await publicProfileRepository.updatePublicProfile(
            uid: uid, displayName: displayName, photoUrl: photoUrl, bio: bio, approximateAreaLabel: approximateAreaLabel
        )
    }

    func updatePrivateDetails(uid: String, dateOfBirth: String?, gender: String?) async -> DomainResult<Void> {
        let current = await userRepository.getPrivateProfile(uid: uid)
        guard case let .success(profile) = current else {
            if case let .failure(error) = current { return .failure(error) }
            return .failure(.unknown(message: nil))
        }
        return await userRepository.updatePrivateProfile(
            uid: uid,
            homeLocationLabel: profile.homeLocationLabel,
            homeGeo: profile.homeGeo,
            homeGeohash: profile.homeGeohash,
            homeCity: profile.homeCity,
            homeState: profile.homeState,
            homeCountry: profile.homeCountry,
            timezone: profile.timezone,
            searchRadiusMiles: profile.searchRadiusMiles,
            interests: profile.interests,
            notificationPreferences: profile.notificationPreferences,
            dateOfBirth: dateOfBirth,
            gender: gender
        )
    }

    func updateRecentLocationLabels(uid: String, labels: [String]) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.privateProfileDoc(uid))
                .updateData(["recentLocationLabels": labels, "updatedAt": FieldValue.serverTimestamp()])
        }
    }
}
