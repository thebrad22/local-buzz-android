package com.localbuzz.app.core.itinerary

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.localbuzz.app.domain.model.TripItem
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Pure, Android-`Intent`-free computation of what a calendar entry for [TripItem] should contain — split out from [ItineraryCalendarIntent] so it's directly unit-testable on the JVM without Robolectric. */
data class CalendarIntentFields(
    val title: String,
    val startInstant: Instant,
    val endInstant: Instant,
    val timezoneId: String,
    val location: String?,
    val description: String?,
)

/**
 * Generic per-itinerary-item calendar insertion, mirroring
 * `core.common.ExternalIntents.launchAddToCalendar`'s Event-specific shape
 * but for any [TripItem] type. Deliberately not added to `ExternalIntents`
 * itself (shared file, out of this chunk's ownership) — same safety
 * invariants: `ACTION_INSERT` only, never requests `WRITE_CALENDAR`, a
 * missing end time defaults to a documented 2-hour duration, and a missing
 * [TripItem.date] simply means no calendar action is offered (checked by
 * the caller via [canAddToCalendar]).
 */
object ItineraryCalendarIntent {

    private val DEFAULT_DURATION: Duration = Duration.ofHours(2)
    private val DEFAULT_START_TIME: LocalTime = LocalTime.of(9, 0)

    fun canAddToCalendar(item: TripItem): Boolean = item.date != null

    fun buildFields(item: TripItem, fallbackTimezone: String?): CalendarIntentFields? {
        val date = item.date ?: return null
        val zoneId = runCatching { ZoneId.of(item.timezone ?: fallbackTimezone ?: ZoneId.systemDefault().id) }
            .getOrDefault(ZoneId.systemDefault())
        val startTime = item.startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: DEFAULT_START_TIME
        val startInstant = LocalDateTime.of(date, startTime).atZone(zoneId).toInstant()
        val endTime = item.endTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val endInstant = if (endTime != null) {
            LocalDateTime.of(date, endTime).atZone(zoneId).toInstant()
        } else {
            startInstant.plus(DEFAULT_DURATION)
        }
        val location = listOfNotNull(item.venueName, item.address?.line1, item.address?.city).joinToString(", ").ifBlank { null }
        return CalendarIntentFields(
            title = item.title,
            startInstant = startInstant,
            endInstant = endInstant,
            timezoneId = zoneId.id,
            location = location,
            description = item.notes?.take(500)?.ifBlank { null },
        )
    }

    /** Returns `false` if [item] has no date or no calendar app is installed to handle the intent. */
    fun launchAddToCalendar(context: Context, item: TripItem, fallbackTimezone: String?): Boolean {
        val fields = buildFields(item, fallbackTimezone) ?: return false
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE, fields.title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, fields.startInstant.toEpochMilli())
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, fields.endInstant.toEpochMilli())
            putExtra(CalendarContract.Events.EVENT_TIMEZONE, fields.timezoneId)
            if (fields.location != null) putExtra(CalendarContract.Events.EVENT_LOCATION, fields.location)
            if (fields.description != null) putExtra(CalendarContract.Events.DESCRIPTION, fields.description)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (error: ActivityNotFoundException) {
            false
        }
    }
}
