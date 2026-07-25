package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.time.HomeDateRanges
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Adds "Tomorrow" and an arbitrary custom-date-range boundary to
 * [HomeDateRanges]'s Today/Weekend math, reusing that object's DST-safe
 * `ZonedDateTime` approach rather than duplicating it.
 */
object ExploreDateRanges {
    fun tomorrowRange(clock: Clock, zone: ZoneId): ClosedRange<Instant> =
        dayRange(LocalDate.now(clock.withZone(zone)).plusDays(1), zone)

    fun customRange(startDate: LocalDate, endDate: LocalDate, zone: ZoneId): ClosedRange<Instant> {
        val start = startDate.atStartOfDay(zone).toInstant()
        val end = endDate.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)
        return start..end
    }

    private fun dayRange(date: LocalDate, zone: ZoneId): ClosedRange<Instant> {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)
        return start..end
    }
}
