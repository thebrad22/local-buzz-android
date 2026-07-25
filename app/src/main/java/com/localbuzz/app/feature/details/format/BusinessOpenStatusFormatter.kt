package com.localbuzz.app.feature.details.format

import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.feature.home.format.BusinessHoursCalculator
import com.localbuzz.app.feature.home.format.BusinessOpenState
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The exact "Open" / "Closed" / "Closes at 8:00 PM" / "Opens at 9:00 AM" /
 * "Hours unavailable" text (`APP_SPEC.md`) — layered on top of
 * `feature.home.format.BusinessHoursCalculator.currentState` (which only
 * resolves the coarse OPEN/CLOSED/HOURS_UNAVAILABLE state, reused as-is
 * rather than duplicated) to also find the *next transition time*. Missing
 * hours never resolve to "Closed" — only ever "Hours unavailable"
 * (`APP_SPEC.md`: "do not assume missing hours means closed").
 */
object BusinessOpenStatusFormatter {
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun statusText(hours: BusinessHours?, clock: Clock): String {
        val state = BusinessHoursCalculator.currentState(hours, clock)
        if (hours == null || state == BusinessOpenState.HOURS_UNAVAILABLE) return "Hours unavailable"
        val zone = runCatching { ZoneId.of(hours.timezone) }.getOrNull() ?: return "Hours unavailable"
        val now = clock.instant().atZone(zone)
        return when (state) {
            BusinessOpenState.OPEN -> closingTimeToday(hours, now.dayOfWeek, now.toLocalTime())?.let { "Closes at ${it.format(timeFormatter)}" } ?: "Open"
            BusinessOpenState.CLOSED -> nextOpenLabel(hours, now.dayOfWeek, now.toLocalTime())
            BusinessOpenState.HOURS_UNAVAILABLE -> "Hours unavailable"
        }
    }

    private fun closingTimeToday(hours: BusinessHours, today: DayOfWeek, nowTime: LocalTime): LocalTime? {
        val dayHours = hours.weekly[today.weeklyKey()] ?: return null
        return dayHours.intervals.firstNotNullOfOrNull { interval ->
            val opens = runCatching { LocalTime.parse(interval.opensAt) }.getOrNull() ?: return@firstNotNullOfOrNull null
            val closes = runCatching { LocalTime.parse(interval.closesAt) }.getOrNull() ?: return@firstNotNullOfOrNull null
            val isOpenNow = if (closes <= opens) nowTime >= opens || nowTime < closes else nowTime in opens..closes
            if (isOpenNow) closes else null
        }
    }

    private fun nextOpenLabel(hours: BusinessHours, today: DayOfWeek, nowTime: LocalTime): String {
        // Check today's remaining intervals first, then the next 6 days.
        for (offset in 0..7) {
            val day = today.plus(offset.toLong())
            val dayHours = hours.weekly[day.weeklyKey()] ?: continue
            if (dayHours.closed) continue
            val nextOpen = dayHours.intervals
                .mapNotNull { interval -> runCatching { LocalTime.parse(interval.opensAt) }.getOrNull() }
                .filter { offset > 0 || it > nowTime }
                .minOrNull()
                ?: continue
            return if (offset == 0) {
                "Opens at ${nextOpen.format(timeFormatter)}"
            } else {
                "Opens ${day.shortLabel()} at ${nextOpen.format(timeFormatter)}"
            }
        }
        return "Closed"
    }

    private fun DayOfWeek.weeklyKey(): String = name.lowercase()
    private fun DayOfWeek.shortLabel(): String = getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
}

/** Weekly-hours-section display row, one per day — `DayHours` already has
 * everything needed; this just adds the resolved weekday label. */
data class WeeklyHoursRow(val dayLabel: String, val isToday: Boolean, val dayHours: DayHours)

fun BusinessHours.toWeeklyRows(today: DayOfWeek): List<WeeklyHoursRow> =
    BusinessHours.WEEKDAYS.map { key ->
        val day = DayOfWeek.valueOf(key.uppercase())
        WeeklyHoursRow(
            dayLabel = day.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()),
            isToday = day == today,
            dayHours = weekly[key] ?: DayHours(closed = true),
        )
    }
