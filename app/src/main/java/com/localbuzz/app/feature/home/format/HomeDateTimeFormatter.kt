package com.localbuzz.app.feature.home.format

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Card-facing date/time text — every function takes an explicit [ZoneId]
 * (the event's own zone, resolved by `HomeDateRanges.zoneForEvent`), never
 * the bare device timezone. */
object HomeDateTimeFormatter {
    private val monthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)
    private val dayFormatter = DateTimeFormatter.ofPattern("d", Locale.US)
    private val startDateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.US)
    private val monthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    /** (month abbreviation, day-of-month) for the small date badge on an
     * event card, e.g. ("JUL", "22"). */
    fun dateBadge(startAt: Instant, zone: ZoneId): Pair<String, String> {
        val zoned = startAt.atZone(zone)
        return zoned.format(monthFormatter).uppercase(Locale.US) to zoned.format(dayFormatter)
    }

    fun startDateTime(startAt: Instant, zone: ZoneId): String = startAt.atZone(zone).format(startDateTimeFormatter)

    /** "Ends in 45m" / "Ends in 6h" / "Ends Jul 30" / "Expired" — expiration
     * urgency text for the Special card, per `APP_SPEC.md`: "clearly show
     * expiration." */
    fun expirationLabel(expiresAt: Instant, now: Instant, zone: ZoneId): String {
        val remaining = Duration.between(now, expiresAt)
        if (remaining.isNegative || remaining.isZero) return "Expired"
        val hours = remaining.toHours()
        return when {
            hours < 1 -> "Ends in ${remaining.toMinutes().coerceAtLeast(1)}m"
            hours < 24 -> "Ends in ${hours}h"
            else -> "Ends ${expiresAt.atZone(zone).format(monthDayFormatter)}"
        }
    }
}
