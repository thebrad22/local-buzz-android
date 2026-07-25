package com.localbuzz.app.domain.usecase.business

import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval

/**
 * Pure validation + editing helpers for the registration/edit "Hours" step.
 * Supports closed days, a single interval, multiple intervals per day, and
 * overnight intervals (`closesAt` numerically before `opensAt`, e.g.
 * `22:00`–`02:00`) per APP_SPEC.md §4.5.
 *
 * Overlap detection normalizes each interval to a same-day minute range,
 * treating an overnight interval as `[opensAt, closesAt + 24h)` — this
 * correctly flags overlaps *within the same day's list of intervals* but
 * deliberately does not attempt to detect a spillover collision with the
 * *next* day's opening interval (e.g. Monday 22:00–02:00 vs. Tuesday
 * 01:00–05:00) — a documented simplification, not an oversight.
 */
object BusinessHoursValidation {

    private val TIME_REGEX = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    private const val MINUTES_PER_DAY = 24 * 60

    /** `null` for a well-formed `HH:mm` string, an error message otherwise. */
    fun validateTimeFormat(time: String): String? =
        if (!TIME_REGEX.matches(time)) "Use 24-hour HH:mm format (e.g. 09:00)." else null

    private fun OpeningInterval.toMinuteRange(): IntRange {
        val open = minutesOf(opensAt)
        val closeRaw = minutesOf(closesAt)
        val close = if (closeRaw <= open) closeRaw + MINUTES_PER_DAY else closeRaw
        return open until close
    }

    private fun minutesOf(time: String): Int {
        val (h, m) = time.split(":").map { it.toInt() }
        return h * 60 + m
    }

    private fun IntRange.overlaps(other: IntRange): Boolean =
        first < other.last + 1 && other.first < last + 1

    /** All per-interval + cross-interval errors for one day, in order. */
    fun validateDay(day: DayHours): List<String> {
        if (day.closed) return emptyList()
        if (day.intervals.isEmpty()) return listOf("Add at least one interval, or mark this day closed.")

        val errors = mutableListOf<String>()
        for (interval in day.intervals) {
            validateTimeFormat(interval.opensAt)?.let { errors += it }
            validateTimeFormat(interval.closesAt)?.let { errors += it }
            if (interval.opensAt == interval.closesAt) {
                errors += "Opening and closing time cannot be the same."
            }
        }
        if (errors.isNotEmpty()) return errors

        val ranges = day.intervals.map { it.toMinuteRange() }
        for (i in ranges.indices) {
            for (j in i + 1 until ranges.size) {
                if (ranges[i].overlaps(ranges[j])) {
                    errors += "Intervals ${day.intervals[i].opensAt}–${day.intervals[i].closesAt} and " +
                        "${day.intervals[j].opensAt}–${day.intervals[j].closesAt} overlap."
                }
            }
        }
        return errors
    }

    /** Every weekday's errors, keyed by weekday name; days with no errors are omitted. */
    fun validate(hours: BusinessHours): Map<String, List<String>> =
        BusinessHours.WEEKDAYS.mapNotNull { day ->
            val dayHours = hours.weekly[day] ?: return@mapNotNull null
            val errors = validateDay(dayHours)
            if (errors.isEmpty()) null else day to errors
        }.toMap()

    fun isValid(hours: BusinessHours): Boolean = validate(hours).isEmpty()

    /** Returns a new weekly map with [source]'s hours copied onto every day in [targetDays]. */
    fun copyToOtherDays(
        weekly: Map<String, DayHours>,
        source: String,
        targetDays: List<String>,
    ): Map<String, DayHours> {
        val sourceHours = weekly[source] ?: return weekly
        return weekly.toMutableMap().apply {
            targetDays.forEach { day -> this[day] = sourceHours.copy() }
        }
    }

    /** A default all-closed week, used when a business first enters the Hours step. */
    fun emptyWeek(): Map<String, DayHours> = BusinessHours.WEEKDAYS.associateWith { DayHours(closed = true) }
}
