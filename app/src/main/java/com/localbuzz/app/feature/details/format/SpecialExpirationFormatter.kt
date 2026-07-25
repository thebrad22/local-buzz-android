package com.localbuzz.app.feature.details.format

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Special-detail expiration urgency text — distinct wording from
 * `feature.home.format.HomeDateTimeFormatter.expirationLabel` (which is
 * card-space-constrained: "Ends in 45m"). `APP_SPEC.md`'s detail-screen
 * wording is calendar-day-relative ("Ends today"/"Ends tomorrow"/"N days
 * remaining") rather than a live countdown — deliberately not a
 * manipulative ticking timer.
 */
object SpecialExpirationFormatter {
    fun format(expiresAt: Instant, now: Instant, zone: ZoneId): String {
        if (!expiresAt.isAfter(now)) return "Expired"
        val today = now.atZone(zone).toLocalDate()
        val expiryDate = expiresAt.atZone(zone).toLocalDate()
        val daysUntil = Duration.between(today.atStartOfDay(zone), expiryDate.atStartOfDay(zone)).toDays()
        return when (daysUntil) {
            0L -> "Ends today"
            1L -> "Ends tomorrow"
            else -> "$daysUntil days remaining"
        }
    }
}
