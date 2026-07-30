import Foundation

/// Mirrors Android's `domain.repository.SavedItemRepository` — ported here
/// (not a dedicated later chunk) because Explore's results/trending cards
/// need working save/unsave, same "necessary boundary extension" reasoning
/// as `FeedItem`/the card components.
protocol SavedItemRepository {
    /// Idempotent — saving the same entity twice is a safe no-op
    /// (deterministic document ID).
    func saveItem(uid: String, entityType: SavedItemEntityType, entityId: String) async -> DomainResult<Void>
    func unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String) async -> DomainResult<Void>
    func observeSavedItems(uid: String) -> AsyncStream<DomainResult<[SavedItem]>>
}
