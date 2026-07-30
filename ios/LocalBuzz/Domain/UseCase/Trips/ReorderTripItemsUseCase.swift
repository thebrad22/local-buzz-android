import Foundation

/// Persists a manual drag-and-drop (or Move Up/Move Down) reorder as a
/// single batched Firestore write — never one write per drag frame. Callers
/// should only invoke this once after a drop/completed movement, not on
/// every intermediate drag position (the UI layer enforces that; this use
/// case just guarantees the persistence itself is one batch regardless).
/// Mirrors Android's `ReorderTripItemsUseCase`.
struct ReorderTripItemsUseCase {
    let tripRepository: TripRepository

    func callAsFunction(tripId: String, orderedItemIds: [String]) async -> DomainResult<Void> {
        let updates = orderedItemIds.enumerated().map { (itemId: $0.element, sortOrder: $0.offset) }
        return await tripRepository.batchUpdateSortOrders(tripId: tripId, sortOrders: updates)
    }
}
