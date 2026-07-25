package com.localbuzz.app.core.itinerary

import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Plain-text formatting for the Android Sharesheet (`ExternalIntents.launchShare`).
 * Never includes a private Firestore path or document ID — only human-readable
 * trip/day/item content, matching the "no private Firestore paths in shared
 * text" requirement.
 */
object TripShareTextBuilder {

    private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")

    fun buildTripShareText(trip: Trip, days: List<DayGrouper.Day>): String {
        val builder = StringBuilder()
        builder.appendLine(trip.name)
        if (!trip.destinationLabel.isNullOrBlank()) builder.appendLine(trip.destinationLabel)
        builder.appendLine(dateRangeLabel(trip))
        days.forEach { day ->
            if (day.items.isEmpty()) return@forEach
            builder.appendLine()
            builder.appendLine(day.date.format(DAY_FORMAT))
            day.items.forEach { item -> builder.appendLine("  ${itemLine(item)}") }
        }
        return builder.toString().trimEnd()
    }

    fun buildItemShareText(trip: Trip, item: TripItem): String {
        val builder = StringBuilder()
        builder.appendLine(item.title)
        builder.appendLine("From: ${trip.name}")
        if (item.date != null) builder.appendLine("${item.date.format(DAY_FORMAT)}${item.startTime?.let { " at $it" }.orEmpty()}")
        if (!item.venueName.isNullOrBlank()) builder.appendLine(item.venueName)
        if (!item.notes.isNullOrBlank()) builder.appendLine(item.notes)
        return builder.toString().trimEnd()
    }

    private fun itemLine(item: TripItem): String {
        val time = item.startTime ?: "Time TBD"
        val venue = item.venueName?.let { " @ $it" }.orEmpty()
        return "$time — ${item.title}$venue"
    }

    private fun dateRangeLabel(trip: Trip): String {
        val sameMonth = trip.startDate.month == trip.endDate.month && trip.startDate.year == trip.endDate.year
        val startLabel = trip.startDate.format(DateTimeFormatter.ofPattern("MMM d"))
        val endLabel = if (sameMonth) trip.endDate.dayOfMonth.toString() else trip.endDate.format(DateTimeFormatter.ofPattern("MMM d"))
        return "$startLabel–$endLabel, ${trip.endDate.year}"
    }

    /** Exposed for previews/tests that want a locale-correct weekday label without the full builder. */
    fun weekdayLabel(dayOfWeek: java.time.DayOfWeek): String = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
}
