package com.localbuzz.app.core.itinerary

import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import java.time.LocalTime

enum class TripConflictType {
    TIME_OVERLAP,
    IMPOSSIBLE_SAME_TIME,
    END_BEFORE_START,
    OUTSIDE_TRIP_DATES,
    DUPLICATE_EVENT,
    MISSING_TIME,
}

enum class TripConflictSeverity {
    /** Cannot be resolved by reordering alone (e.g. two fixed items collide) — the user must edit one of the items. */
    BLOCKING,
    /** Resolvable — e.g. two flexible items overlap and reordering/optimization could fix it. */
    WARNING,
    /** Not a problem, just missing information (e.g. no start time set yet). */
    INFO,
}

data class TripConflict(
    val type: TripConflictType,
    val severity: TripConflictSeverity,
    val itemIds: List<String>,
    val message: String,
)

/**
 * Pure, deterministic conflict detection over a trip's items — no network,
 * no wall-clock dependency (every check compares items/dates to each other
 * or to the trip's own date range, never to "now"), so this is directly
 * unit-testable with plain fixtures. Uses `java.time` exclusively.
 */
object ConflictDetector {

    fun detectConflicts(trip: Trip, items: List<TripItem>): List<TripConflict> {
        val conflicts = mutableListOf<TripConflict>()
        conflicts += detectOutsideTripDates(trip, items)
        conflicts += detectEndBeforeStart(items)
        conflicts += detectMissingTime(items)
        conflicts += detectDuplicateEvents(items)
        conflicts += detectTimeOverlaps(trip, items)
        return conflicts
    }

    private fun detectOutsideTripDates(trip: Trip, items: List<TripItem>): List<TripConflict> =
        items.filter { item -> item.date != null && (item.date.isBefore(trip.startDate) || item.date.isAfter(trip.endDate)) }
            .map { item ->
                TripConflict(
                    type = TripConflictType.OUTSIDE_TRIP_DATES,
                    severity = TripConflictSeverity.WARNING,
                    itemIds = listOf(item.id),
                    message = "\"${item.title}\" is scheduled on ${item.date} — outside the trip's ${trip.startDate}–${trip.endDate} range.",
                )
            }

    private fun detectEndBeforeStart(items: List<TripItem>): List<TripConflict> =
        items.mapNotNull { item ->
            val start = item.startTime?.let(::parseTimeOrNull) ?: return@mapNotNull null
            val end = item.endTime?.let(::parseTimeOrNull) ?: return@mapNotNull null
            if (!end.isAfter(start)) {
                TripConflict(
                    type = TripConflictType.END_BEFORE_START,
                    severity = TripConflictSeverity.BLOCKING,
                    itemIds = listOf(item.id),
                    message = "\"${item.title}\" ends at ${item.endTime}, which isn't after its start time ${item.startTime}.",
                )
            } else {
                null
            }
        }

    private fun detectMissingTime(items: List<TripItem>): List<TripConflict> =
        items.filter { it.date != null && it.startTime == null }
            .map { item ->
                TripConflict(
                    type = TripConflictType.MISSING_TIME,
                    severity = TripConflictSeverity.INFO,
                    itemIds = listOf(item.id),
                    message = "\"${item.title}\" has no start time yet.",
                )
            }

    private fun detectDuplicateEvents(items: List<TripItem>): List<TripConflict> =
        items.filter { it.eventId != null }
            .groupBy { it.eventId }
            .filter { (_, group) -> group.size > 1 }
            .map { (_, group) ->
                TripConflict(
                    type = TripConflictType.DUPLICATE_EVENT,
                    severity = TripConflictSeverity.WARNING,
                    itemIds = group.map { it.id },
                    message = "\"${group.first().title}\" was added to this trip more than once.",
                )
            }

    private fun detectTimeOverlaps(trip: Trip, items: List<TripItem>): List<TripConflict> {
        val conflicts = mutableListOf<TripConflict>()
        val days = DayGrouper.groupByDay(trip, items)
        days.forEach { day ->
            val timed = day.items.mapNotNull { item ->
                val start = item.startTime?.let(::parseTimeOrNull) ?: return@mapNotNull null
                val end = item.endTime?.let(::parseTimeOrNull) ?: start
                Triple(item, start, end)
            }
            for (i in timed.indices) {
                for (j in (i + 1) until timed.size) {
                    val (itemA, startA, endA) = timed[i]
                    val (itemB, startB, endB) = timed[j]
                    val overlaps = startA.isBefore(endB) && startB.isBefore(endA)
                    if (overlaps) {
                        val bothFixed = itemA.isFixed && itemB.isFixed
                        conflicts += TripConflict(
                            type = if (bothFixed) TripConflictType.IMPOSSIBLE_SAME_TIME else TripConflictType.TIME_OVERLAP,
                            severity = if (bothFixed) TripConflictSeverity.BLOCKING else TripConflictSeverity.WARNING,
                            itemIds = listOf(itemA.id, itemB.id),
                            message = "\"${itemA.title}\" and \"${itemB.title}\" overlap on ${day.date}.",
                        )
                    }
                }
            }
        }
        return conflicts
    }

    private fun parseTimeOrNull(value: String): LocalTime? = runCatching { LocalTime.parse(value) }.getOrNull()
}
