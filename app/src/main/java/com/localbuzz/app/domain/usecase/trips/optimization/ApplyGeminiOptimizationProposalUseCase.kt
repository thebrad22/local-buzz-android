package com.localbuzz.app.domain.usecase.trips.optimization

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.repository.TripRepository
import javax.inject.Inject

/**
 * Applies (or undoes) selected changes from a [GeminiTripOptimizationProposal].
 * Re-reads the trip's current items first and rejects with
 * [DomainError.Conflict] if they've changed since the proposal was
 * generated (`[computeItemsVersion] != proposal.itemsVersion`) — a stale
 * proposal is never silently applied over a later manual edit; the caller
 * must regenerate. Only [GeminiTripOptimizationChange.isApplicable] changes
 * are ever written — `keep`/`suggest_removal`/`suggest_alternative`/
 * `add_optional_break` are informational only — and only for items that are
 * still not fixed in the fresh read (defense in depth on top of the
 * backend's own fixed-item rejection).
 *
 * A same-day reorder is one batched [TripRepository.batchUpdateSortOrders]
 * write (matching Basic Optimization's own apply path,
 * `ApplyOptimizationProposalUseCase` in Trips Core). A day move additionally
 * needs one [TripRepository.updateTripItem] call per item — the only method
 * able to write [TripItem.date] — since [TripRepository] (owned by Trips
 * Core, out of this chunk's file-ownership) has no batched date-update
 * method; see `FEATURE_STATUS.md` for this documented limitation.
 */
class ApplyGeminiOptimizationProposalUseCase @Inject constructor(
    private val tripRepository: TripRepository,
) {

    suspend fun apply(proposal: GeminiTripOptimizationProposal, selectedItemIds: Set<String>): DomainResult<AppliedGeminiOptimization> {
        val currentItems = when (val result = tripRepository.getTripItems(proposal.tripId)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }
        if (computeItemsVersion(currentItems) != proposal.itemsVersion) {
            return DomainResult.Failure(DomainError.Conflict)
        }
        val currentById = currentItems.associateBy { it.id }

        val toApply = proposal.applicableChanges.filter { change ->
            change.itemId in selectedItemIds && currentById[change.itemId]?.isFixed == false
        }
        if (toApply.isEmpty()) return DomainResult.Success(AppliedGeminiOptimization(emptyList()))

        val (sameDay, dayMoves) = toApply.partition { !it.movesDay }

        if (sameDay.isNotEmpty()) {
            val updates = sameDay.map { it.itemId to it.proposedOrder!! }
            when (val result = tripRepository.batchUpdateSortOrders(proposal.tripId, updates)) {
                is DomainResult.Failure -> return result
                is DomainResult.Success -> Unit
            }
        }

        for (change in dayMoves) {
            val current = currentById[change.itemId] ?: continue
            when (val result = writeDate(proposal.tripId, current, change.proposedDay ?: current.date)) {
                is DomainResult.Failure -> return result
                is DomainResult.Success -> Unit
            }
        }
        if (dayMoves.isNotEmpty()) {
            val orderUpdates = dayMoves.map { it.itemId to it.proposedOrder!! }
            when (val result = tripRepository.batchUpdateSortOrders(proposal.tripId, orderUpdates)) {
                is DomainResult.Failure -> return result
                is DomainResult.Success -> Unit
            }
        }

        return DomainResult.Success(AppliedGeminiOptimization(toApply))
    }

    suspend fun undo(proposal: GeminiTripOptimizationProposal, applied: AppliedGeminiOptimization): DomainResult<Unit> {
        if (applied.isEmpty) return DomainResult.Success(Unit)
        val currentItems = when (val result = tripRepository.getTripItems(proposal.tripId)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }
        val currentById = currentItems.associateBy { it.id }
        val (sameDay, dayMoves) = applied.appliedChanges.partition { !it.movesDay }

        for (change in dayMoves) {
            val current = currentById[change.itemId] ?: continue
            when (val result = writeDate(proposal.tripId, current, change.previousDay ?: current.date)) {
                is DomainResult.Failure -> return result
                is DomainResult.Success -> Unit
            }
        }
        val dayMoveOrderUpdates = dayMoves.mapNotNull { change -> change.previousOrder?.let { change.itemId to it } }
        if (dayMoveOrderUpdates.isNotEmpty()) {
            when (val result = tripRepository.batchUpdateSortOrders(proposal.tripId, dayMoveOrderUpdates)) {
                is DomainResult.Failure -> return result
                is DomainResult.Success -> Unit
            }
        }

        val sameDayOrderUpdates = sameDay.mapNotNull { change -> change.previousOrder?.let { change.itemId to it } }
        if (sameDayOrderUpdates.isNotEmpty()) {
            when (val result = tripRepository.batchUpdateSortOrders(proposal.tripId, sameDayOrderUpdates)) {
                is DomainResult.Failure -> return result
                is DomainResult.Success -> Unit
            }
        }
        return DomainResult.Success(Unit)
    }

    private suspend fun writeDate(tripId: String, current: TripItem, date: java.time.LocalDate?): DomainResult<Unit> =
        tripRepository.updateTripItem(
            tripId = tripId,
            itemId = current.id,
            title = current.title,
            date = date,
            startTime = current.startTime,
            endTime = current.endTime,
            timezone = current.timezone,
            venueName = current.venueName,
            address = current.address,
            geo = current.geo,
            costLabel = current.costLabel,
            notes = current.notes,
            isFixed = current.isFixed,
        )

    companion object {
        /** `itemCount:maxUpdatedAtMillis` — must match `computeItemsVersion` in `optimizeTrip.ts` exactly for staleness detection to be meaningful. */
        fun computeItemsVersion(items: List<TripItem>): String {
            val maxUpdatedAt = items.maxOfOrNull { it.updatedAt?.toEpochMilli() ?: 0L } ?: 0L
            return "${items.size}:$maxUpdatedAt"
        }
    }
}
