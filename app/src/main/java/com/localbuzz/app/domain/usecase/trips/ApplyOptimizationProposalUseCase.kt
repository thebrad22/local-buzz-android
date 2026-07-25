package com.localbuzz.app.domain.usecase.trips

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.TripRepository
import javax.inject.Inject

/**
 * Applies (or undoes) a [TripOptimizationProposal] — since the proposal
 * already carries each changed item's `previousSortOrder`/`proposedSortOrder`,
 * undo is just re-applying the same changes with those two swapped. Nothing
 * is written until [apply] is explicitly called (`APP_SPEC.md`: "explicit
 * Accept/Discard, never silently applied").
 */
class ApplyOptimizationProposalUseCase @Inject constructor(
    private val tripRepository: TripRepository,
) {
    suspend fun apply(proposal: TripOptimizationProposal): DomainResult<Unit> {
        val updates = proposal.changes.map { it.itemId to it.proposedSortOrder }
        if (updates.isEmpty()) return DomainResult.Success(Unit)
        return tripRepository.batchUpdateSortOrders(proposal.tripId, updates)
    }

    suspend fun undo(proposal: TripOptimizationProposal): DomainResult<Unit> {
        val updates = proposal.changes.map { it.itemId to it.previousSortOrder }
        if (updates.isEmpty()) return DomainResult.Success(Unit)
        return tripRepository.batchUpdateSortOrders(proposal.tripId, updates)
    }
}
