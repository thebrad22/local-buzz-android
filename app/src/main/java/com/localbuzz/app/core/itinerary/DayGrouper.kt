package com.localbuzz.app.core.itinerary

import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import java.time.LocalDate

/**
 * Groups a trip's items into one bucket per calendar day of the trip
 * ([Trip.startDate]..[Trip.endDate] inclusive), plus a separate unscheduled
 * bucket for items with no [TripItem.date] yet. [TripItem.date] is already a
 * timezone-agnostic `LocalDate` (`DATA_MODEL.md` §3 — "a trip day is a
 * calendar concept, not an instant"), so grouping itself is a plain
 * `groupBy`; the timezone-aware part of this system is upstream, at the
 * point an [com.localbuzz.app.domain.model.Event]'s `Instant startAt` is
 * converted into a `LocalDate`/time-of-day pair using the event's own zone
 * (see `AddLocalBuzzEventViewModel`) before it ever reaches a [TripItem].
 */
object DayGrouper {

    data class Day(val date: LocalDate, val items: List<TripItem>)

    /** Stable within-day ordering: earliest start time first (items with no
     * time sort last), ties broken by [TripItem.sortOrder]. */
    val WITHIN_DAY_ORDER: Comparator<TripItem> = compareBy({ it.startTime ?: "24:00" }, { it.sortOrder })

    fun groupByDay(trip: Trip, items: List<TripItem>): List<Day> {
        val byDate = items.filter { it.date != null }.groupBy { it.date!! }
        val days = generateSequence(trip.startDate) { it.plusDays(1) }
            .takeWhile { !it.isAfter(trip.endDate) }
            .toList()
        return days.map { date -> Day(date, (byDate[date].orEmpty()).sortedWith(WITHIN_DAY_ORDER)) }
    }

    fun unscheduledItems(items: List<TripItem>): List<TripItem> =
        items.filter { it.date == null }.sortedBy { it.sortOrder }
}
