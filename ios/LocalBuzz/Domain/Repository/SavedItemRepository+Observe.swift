import Foundation

extension SavedItemRepository {
    /// Whether one specific entity is currently saved — reuses the single
    /// `observeSavedItems` listener rather than adding a second query shape.
    /// Mirrors Android's `SavedItemRepository.observeIsSaved` extension.
    func observeIsSaved(uid: String, entityType: SavedItemEntityType, entityId: String) -> AsyncStream<DomainResult<Bool>> {
        let source = observeSavedItems(uid: uid)
        return AsyncStream { continuation in
            let task = Task {
                for await result in source {
                    continuation.yield(result.map { items in
                        items.contains { $0.entityType == entityType && $0.entityId == entityId }
                    })
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }
}
