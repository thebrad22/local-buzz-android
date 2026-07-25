package com.localbuzz.app.domain.usecase.trips

import com.localbuzz.app.core.itinerary.ConflictDetector
import com.localbuzz.app.core.itinerary.DayGrouper
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.core.itinerary.TripConflictSeverity
import javax.inject.Inject

/**
 * Deterministic "Basic Optimization" — see `TripGeminiContracts.kt` for why
 * this produces a [TripOptimizationProposal] in the exact shape a future
 * Gemini optimizer will also produce.
 *
 * Algorithm, per day (see `TRIPS.md` for the full write-up):
 * 1. Fixed items ([TripItem.isFixed]) keep their exact slot — never moved,
 *    never included in the proposal's `changes`.
 * 2. The remaining ("flexible") slots for that day are refilled with a
 *    reordered flexible sequence:
 *    - If every flexible item that day has coordinates, a greedy
 *      nearest-neighbor walk starting from the day's first fixed item (or
 *      the first flexible item if the day has no fixed item) groups
 *      geographically close items together ("group geographically close
 *      flexible items when safe").
 *    - Otherwise (any flexible item missing coordinates), falls back to
 *      sorting flexible items by their existing start time — never guesses
 *      a coordinate, and flags a [TripOptimizationWarningType.LOW_CONFIDENCE]
 *      warning so the preview explains why that day wasn't grouped.
 * 3. Only [TripItem.sortOrder] is ever proposed as changed — no item's
 *    `date`/`startTime`/`endTime` is ever touched by this optimizer, which
 *    is what makes "never alter factual event times" trivially true here.
 * 4. Existing conflicts ([ConflictDetector]) are attached as
 *    [TripOptimizationWarning]s ("flag conflicts") — this optimizer never
 *    tries to silently resolve them by moving a time.
 */
class BasicItineraryOptimizer @Inject constructor() {

    fun generateProposal(trip: Trip, items: List<TripItem>): TripOptimizationProposal {
        val days = DayGrouper.groupByDay(trip, items)
        val changes = mutableListOf<TripOptimizationChange>()
        val warnings = mutableListOf<TripOptimizationWarning>()
        var sortCursor = 0

        days.forEach { day ->
            val originalOrder = day.items.sortedBy { it.sortOrder }
            val flexibleSlots = originalOrder.withIndex().filter { !it.value.isFixed }.map { it.index }
            val flexibleItems = flexibleSlots.map { originalOrder[it] }

            val newFlexibleSequence = if (flexibleItems.size > 1) {
                reorderFlexibleItems(day, originalOrder, flexibleItems, warnings)
            } else {
                flexibleItems
            }

            val resultOrder = originalOrder.toMutableList()
            flexibleSlots.forEachIndexed { slotPosition, itemIndex -> resultOrder[itemIndex] = newFlexibleSequence[slotPosition] }

            resultOrder.forEach { item ->
                val proposedSortOrder = sortCursor++
                if (!item.isFixed && proposedSortOrder != item.sortOrder) {
                    changes += TripOptimizationChange(
                        itemId = item.id,
                        type = TripOptimizationChangeType.REORDERED,
                        previousDate = item.date,
                        proposedDate = item.date,
                        previousStartTime = item.startTime,
                        proposedStartTime = item.startTime,
                        previousSortOrder = item.sortOrder,
                        proposedSortOrder = proposedSortOrder,
                        rationale = "Reordered for a smoother route on ${day.date}.",
                    )
                }
            }
        }

        val unscheduled = DayGrouper.unscheduledItems(items)
        if (unscheduled.isNotEmpty()) {
            warnings += TripOptimizationWarning(
                type = TripOptimizationWarningType.ITEM_UNSCHEDULED,
                itemIds = unscheduled.map { it.id },
                message = "${unscheduled.size} item(s) have no date yet, so they weren't included in optimization.",
            )
        }

        ConflictDetector.detectConflicts(trip, items)
            .filter { it.severity != TripConflictSeverity.INFO }
            .forEach { conflict ->
                warnings += TripOptimizationWarning(
                    type = TripOptimizationWarningType.UNRESOLVED_CONFLICT,
                    itemIds = conflict.itemIds,
                    message = conflict.message,
                )
            }

        val summary = if (changes.isEmpty()) {
            "No changes proposed — the itinerary is already in a good order."
        } else {
            "Reordered ${changes.size} item(s) across ${days.size} day(s)." +
                if (warnings.isNotEmpty()) " ${warnings.size} item(s) need your attention." else ""
        }

        return TripOptimizationProposal(
            tripId = trip.id,
            generatedBy = OptimizationSource.BASIC,
            changes = changes,
            warnings = warnings,
            summary = summary,
        )
    }

    private fun reorderFlexibleItems(
        day: DayGrouper.Day,
        originalOrder: List<TripItem>,
        flexibleItems: List<TripItem>,
        warnings: MutableList<TripOptimizationWarning>,
    ): List<TripItem> {
        val allHaveGeo = flexibleItems.all { it.geo != null }
        if (!allHaveGeo) {
            val missing = flexibleItems.filter { it.geo == null }
            warnings += TripOptimizationWarning(
                type = TripOptimizationWarningType.LOW_CONFIDENCE,
                itemIds = missing.map { it.id },
                message = "Some items on ${day.date} are missing a location, so that day wasn't grouped by distance.",
            )
            return flexibleItems.sortedWith(DayGrouper.WITHIN_DAY_ORDER)
        }
        val anchor = originalOrder.firstOrNull { it.isFixed }?.geo ?: flexibleItems.first().geo
        return nearestNeighborOrder(anchor!!, flexibleItems)
    }

    private fun nearestNeighborOrder(anchor: GeoLocation, items: List<TripItem>): List<TripItem> {
        val remaining = items.sortedBy { it.sortOrder }.toMutableList()
        val ordered = mutableListOf<TripItem>()
        var current = anchor
        while (remaining.isNotEmpty()) {
            val next = remaining.minByOrNull { candidate ->
                val geo = candidate.geo!!
                GeoDistance.haversineDistanceMiles(current.latitude, current.longitude, geo.latitude, geo.longitude)
            }!!
            ordered += next
            remaining.remove(next)
            current = next.geo!!
        }
        return ordered
    }
}
