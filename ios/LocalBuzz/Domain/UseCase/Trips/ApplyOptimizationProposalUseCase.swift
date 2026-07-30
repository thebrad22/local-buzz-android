import Foundation

/// Applies (or undoes) a `TripOptimizationProposal` — since the proposal
/// already carries each changed item's `previousSortOrder`/
/// `proposedSortOrder`, undo is just re-applying the same changes with
/// those two swapped. Nothing is written until `apply` is explicitly called
/// (`APP_SPEC.md`: "explicit Accept/Discard, never silently applied").
/// Mirrors Android's `ApplyOptimizationProposalUseCase`.
struct ApplyOptimizationProposalUseCase {
    let tripRepository: TripRepository

    func apply(_ proposal: TripOptimizationProposal) async -> DomainResult<Void> {
        let updates = proposal.changes.map { (itemId: $0.itemId, sortOrder: $0.proposedSortOrder) }
        guard !updates.isEmpty else { return .success(()) }
        return await tripRepository.batchUpdateSortOrders(tripId: proposal.tripId, sortOrders: updates)
    }

    func undo(_ proposal: TripOptimizationProposal) async -> DomainResult<Void> {
        let updates = proposal.changes.map { (itemId: $0.itemId, sortOrder: $0.previousSortOrder) }
        guard !updates.isEmpty else { return .success(()) }
        return await tripRepository.batchUpdateSortOrders(tripId: proposal.tripId, sortOrders: updates)
    }
}
