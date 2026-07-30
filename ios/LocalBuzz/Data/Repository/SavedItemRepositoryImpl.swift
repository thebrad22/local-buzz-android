import FirebaseFirestore
import Foundation

/// Mirrors Android's `SavedItemRepositoryImpl`.
final class SavedItemRepositoryImpl: SavedItemRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func saveItem(uid: String, entityType: SavedItemEntityType, entityId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let savedItemId = FirestorePaths.savedItemId(entityType.rawValue, entityId)
            try await self.firestore().document(FirestorePaths.savedItemDoc(uid, savedItemId))
                .setData(savedItemCreateMap(entityType: entityType, entityId: entityId))
        }
    }

    func unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let savedItemId = FirestorePaths.savedItemId(entityType.rawValue, entityId)
            try await self.firestore().document(FirestorePaths.savedItemDoc(uid, savedItemId)).delete()
        }
    }

    func observeSavedItems(uid: String) -> AsyncStream<DomainResult<[SavedItem]>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        let collection = self.firestore().collection("\(FirestorePaths.users)/\(uid)/\(FirestorePaths.savedItemsSubcollection)")
                        for try await snapshot in collection.snapshotStream() {
                            let items = snapshot.documents.compactMap { try? $0.data(as: SavedItemDto.self).toDomain(uid: uid) }
                            continuation.yield(items)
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
}
