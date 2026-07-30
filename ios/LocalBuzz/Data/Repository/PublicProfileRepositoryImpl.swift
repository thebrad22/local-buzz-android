import FirebaseFirestore
import Foundation

/// Mirrors Android's `PublicProfileRepositoryImpl`.
final class PublicProfileRepositoryImpl: PublicProfileRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getPublicProfile(uid: String) async -> DomainResult<PublicProfile> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.publicProfileDoc(uid)).getDocument()
            return try snapshot.data(as: PublicProfileDto.self).toDomain()
        }
    }

    func observePublicProfile(uid: String) -> AsyncStream<DomainResult<PublicProfile>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.publicProfileDoc(uid)).snapshotStream() {
                            continuation.yield(try snapshot.data(as: PublicProfileDto.self).toDomain())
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

    func createPublicProfile(uid: String, displayName: String?, photoUrl: String?) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.publicProfileDoc(uid))
                .setData(publicProfileCreateMap(displayName: displayName, photoUrl: photoUrl) as [String: Any])
        }
    }

    func updatePublicProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.publicProfileDoc(uid))
                .updateData(publicProfileUpdateMap(displayName: displayName, photoUrl: photoUrl, bio: bio, approximateAreaLabel: approximateAreaLabel) as [String: Any])
        }
    }
}
