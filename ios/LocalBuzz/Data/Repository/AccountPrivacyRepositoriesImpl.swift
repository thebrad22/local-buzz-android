import FirebaseFirestore
import FirebaseFunctions
import Foundation

/// Mirrors Android's `PrivacyRepositoryImpl`.
final class PrivacyRepositoryImpl: PrivacyRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func submitFeedback(
        uid: String,
        category: FeedbackCategory,
        subject: String,
        details: String,
        includeDiagnosticConsent: Bool,
        appVersion: String,
        buildNumber: String
    ) async -> DomainResult<Void> {
        guard !subject.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !details.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            return .failure(.validation(message: "Subject and details are required."))
        }
        return await firestoreCall(firebaseAvailability) {
            // `firestore.rules` validates only `message` (1..2000 chars):
            // subject+details are combined into it; structured fields are
            // stored alongside for a human reviewer.
            let message = String("\(subject)\n\n\(details)".prefix(2000))
            var data: [String: Any] = [
                "uid": uid,
                "message": message,
                "category": category.rawValue,
                "subject": String(subject.prefix(200)),
                "details": String(details.prefix(2000)),
                "createdAt": FieldValue.serverTimestamp()
            ]
            if includeDiagnosticConsent {
                data["diagnostics"] = ["appVersion": appVersion, "buildNumber": buildNumber]
            }
            let reference = self.firestore().collection(FirestorePaths.feedback).document()
            try await reference.setData(data)
            return ()
        }
    }
}

/// Mirrors Android's `DataExportRepositoryImpl`.
final class DataExportRepositoryImpl: DataExportRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let functions: () -> Functions

    init(
        firebaseAvailability: FirebaseAvailability,
        firestore: @escaping () -> Firestore = { Firestore.firestore() },
        functions: @escaping () -> Functions = { Functions.functions() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
        self.functions = functions
    }

    func requestExport(uid: String) async -> DomainResult<String> {
        await callable("requestDataExport", payload: [:], key: "requestId")
    }

    func observeExportRequests(uid: String) -> AsyncStream<DomainResult<[DataExportRequest]>> {
        firestoreObserve(firebaseAvailability) {
            let stream = self.firestore().collection(FirestorePaths.dataExportRequests)
                .whereField("uid", isEqualTo: uid)
                .snapshotStream()
            return AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in stream {
                            // No orderBy (would need a composite index) —
                            // sorted in memory, as on Android.
                            let requests = snapshot.documents
                                .map { Self.map($0) }
                                .sorted { ($0.requestedAt ?? .distantPast) > ($1.requestedAt ?? .distantPast) }
                            continuation.yield(requests)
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

    func deleteExportRecord(requestId: String) async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        let callable = functions().httpsCallable("deleteDataExport")
        return await runCatchingFunctions {
            _ = try await callable.call(["requestId": requestId])
            return ()
        }
    }

    func getDownloadUrl(requestId: String) async -> DomainResult<String> {
        await callable("createDataExportDownload", payload: ["requestId": requestId], key: "downloadUrl")
    }

    private func callable(_ name: String, payload: [String: String], key: String) async -> DomainResult<String> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        let callable = functions().httpsCallable(name)
        return await runCatchingFunctions {
            let result = try await callable.call(payload)
            guard let value = (result.data as? [String: Any])?[key] as? String else {
                throw NSError(domain: "DataExport", code: 0, userInfo: [NSLocalizedDescriptionKey: "Missing \(key) in response"])
            }
            return value
        }
    }

    private static func map(_ doc: QueryDocumentSnapshot) -> DataExportRequest {
        let data = doc.data()
        return DataExportRequest(
            id: doc.documentID,
            uid: data["uid"] as? String ?? "",
            status: DataExportStatus.fromValue(data["status"] as? String),
            failureReason: data["failureReason"] as? String,
            requestedAt: (data["requestedAt"] as? Timestamp)?.dateValue(),
            processedAt: (data["processedAt"] as? Timestamp)?.dateValue(),
            expiresAt: (data["expiresAt"] as? Timestamp)?.dateValue()
        )
    }
}

/// Mirrors Android's `AccountDeletionRepositoryImpl` (owned-businesses
/// lookup folded in — Android's separate `OwnedBusinessesDataSource`).
final class AccountDeletionRepositoryImpl: AccountDeletionRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let functions: () -> Functions

    init(
        firebaseAvailability: FirebaseAvailability,
        firestore: @escaping () -> Firestore = { Firestore.firestore() },
        functions: @escaping () -> Functions = { Functions.functions() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
        self.functions = functions
    }

    /// Owner only — a manager who isn't the owner never blocks deletion.
    func getOwnedBusinesses(uid: String) async -> DomainResult<[Business]> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().collection(FirestorePaths.businesses)
                .whereField("ownerUid", isEqualTo: uid)
                .getDocuments()
            return snapshot.documents.compactMap { try? $0.data(as: BusinessDto.self).toDomain() }
        }
    }

    func requestDeletion(
        uid: String,
        businessDispositions: [BusinessDisposition],
        acknowledgedSubscriptionWarning: Bool
    ) async -> DomainResult<String> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        let payload: [String: Any] = [
            "businessDispositions": businessDispositions.map(\.writeMap),
            "acknowledgedSubscriptionWarning": acknowledgedSubscriptionWarning
        ]
        let callable = functions().httpsCallable("requestAccountDeletion")
        let sendable = payload
        return await runCatchingFunctions {
            let result = try await callable.call(sendable)
            guard let id = (result.data as? [String: Any])?["requestId"] as? String else {
                throw NSError(domain: "AccountDeletion", code: 0, userInfo: [NSLocalizedDescriptionKey: "Missing requestId in response"])
            }
            return id
        }
    }
}
