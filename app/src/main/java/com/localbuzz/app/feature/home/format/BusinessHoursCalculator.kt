package com.localbuzz.app.feature.home.format

import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId

enum class BusinessOpenState { OPEN, CLOSED, HOURS_UNAVAILABLE }

/**
 * Approximate open/closed state for the Business card — always resolved in
 * the business's *own* timezone (`BusinessHours.timezone`), never the
 * device's (`APP_SPEC.md`: "do not calculate open/closed state without
 * considering the business timezone"). Any missing/malformed piece of data
 * (no [BusinessHours] at all, an unparseable timezone, no entry for today,
 * an unparseable interval) resolves to [BusinessOpenState.HOURS_UNAVAILABLE]
 * rather than assuming closed.
 */
object BusinessHoursCalculator {
    fun currentState(hours: BusinessHours?, clock: Clock): BusinessOpenState {
        if (hours == null) return BusinessOpenState.HOURS_UNAVAILABLE
        val zone = runCatching { ZoneId.of(hours.timezone) }.getOrNull() ?: return BusinessOpenState.HOURS_UNAVAILABLE
        val now = clock.instant().atZone(zone)
        val todayKey = now.dayOfWeek.toWeeklyKey()
        val dateKey = now.toLocalDate().toString()

        val override = hours.specialHours.firstOrNull { it.date == dateKey }
        val dayHours: DayHours = when {
            override != null -> DayHours(closed = override.closed, intervals = override.intervals)
            else -> hours.weekly[todayKey] ?: return BusinessOpenState.HOURS_UNAVAILABLE
        }

        if (dayHours.closed) return BusinessOpenState.CLOSED
        if (dayHours.intervals.isEmpty()) return BusinessOpenState.HOURS_UNAVAILABLE

        val nowTime = now.toLocalTime()
        var sawParsableInterval = false
        val isOpen = dayHours.intervals.any { interval ->
            val opens = runCatching { LocalTime.parse(interval.opensAt) }.getOrNull()
            val closes = runCatching { LocalTime.parse(interval.closesAt) }.getOrNull()
            if (opens == null || closes == null) return@any false
            sawParsableInterval = true
            if (closes <= opens) {
                // Overnight interval (e.g. 18:00-02:00).
                nowTime >= opens || nowTime < closes
            } else {
                nowTime >= opens && nowTime < closes
            }
        }
        if (!sawParsableInterval) return BusinessOpenState.HOURS_UNAVAILABLE
        return if (isOpen) BusinessOpenState.OPEN else BusinessOpenState.CLOSED
    }

    private fun DayOfWeek.toWeeklyKey(): String = name.lowercase()
}
