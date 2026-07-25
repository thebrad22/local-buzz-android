package com.localbuzz.app.feature.notifications.format

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Plain relative-time wording for notification-center rows — "Just now" /
 * "12m ago" / "3h ago" / "5d ago" / a short date past a week. Deliberately
 * not a live-updating countdown (matches `SpecialExpirationFormatter`'s
 * precedent of a plain formatted string, not a ticking timer). */
object NotificationTimeFormatter {
    fun format(createdAt: Instant?, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (createdAt == null) return ""
        val duration = Duration.between(createdAt, now)
        if (duration.isNegative) return "Just now"

        val minutes = duration.toMinutes()
        val hours = duration.toHours()
        val days = duration.toDays()

        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days < 7 -> "${days}d ago"
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.getDefault())
                .format(createdAt.atZone(zone))
        }
    }
}
