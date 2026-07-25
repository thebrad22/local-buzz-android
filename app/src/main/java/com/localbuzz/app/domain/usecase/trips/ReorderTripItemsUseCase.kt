package com.localbuzz.app.domain.usecase.trips

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.TripRepository
import javax.inject.Inject

/**
 * Persists a manual drag-and-drop (or Move Up/Move Down) reorder as a single
 * batched Firestore write — never one write per drag frame. Callers should
 * only invoke this once after a drop/completed movement, not on every
 * intermediate drag position (`feature.trips` enforces that; this use case
 * just guarantees the persistence itself is one batch regardless).
 */
class ReorderTripItemsUseCase @Inject constructor(
    private val tripRepository: TripRepository,
) {
    suspend operator fun invoke(tripId: String, orderedItemIds: List<String>): DomainResult<Unit> {
        val updates = orderedItemIds.mapIndexed { index, itemId -> itemId to index }
        return tripRepository.batchUpdateSortOrders(tripId, updates)
    }
}
