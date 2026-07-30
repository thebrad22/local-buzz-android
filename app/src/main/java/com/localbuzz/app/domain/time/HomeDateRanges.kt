package com.localbuzz.app.domain.time

import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure, `Clock`-injected date/timezone math for Home's "Happening Soon" and
 * "This Weekend" sections (`HOME_FEED.md`). Every function takes an explicit
 * [Clock]/[ZoneId] rather than reading the system clock/device timezone
 * directly, so tests can pin "now" and any timezone without Robolectric.
 *
 * Uses `java.time` exclusively — every range is built via `ZonedDateTime`
 * (`LocalDate.atStartOfDay(zone)`/`atTime(...).atZone(zone)`), which resolves
 * daylight-saving gaps/overlaps correctly on its own; no manual hour/second
 * arithmetic that could drift across a DST transition.
 */
object HomeDateRanges {

    /** [00:00:00, 23:59:59.999999999] of "today" in [zone], per [clock]. */
    fun todayRange(clock: Clock, zone: ZoneId): ClosedRange<Instant> =
        dayRange(LocalDate.now(clock.withZone(zone)), zone)

    /** [start-of-today, end-of-day 4 days from now] in [zone], per [clock] --
     * a rolling 5-day window (today plus the next 4 days), used by Home's
     * "Happening soon" section. */
    fun next5DaysRange(clock: Clock, zone: ZoneId): ClosedRange<Instant> {
        val today = LocalDate.now(clock.withZone(zone))
        val start = today.atStartOfDay(zone).toInstant()
        val end = today.plusDays(4).plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)
        return start..end
    }

    /**
     * "This weekend" = Friday 17:00 through Sunday 23:59:59 in [zone].
     * If `now` (per [clock]) falls on a Saturday or Sunday, this returns the
     * *current* weekend (the Friday that already passed), not next week's —
     * otherwise it returns the upcoming (or today, if today is Friday)
     * weekend. Documented definition, `HOME_FEED.md`.
     */
    fun weekendRange(clock: Clock, zone: ZoneId): ClosedRange<Instant> {
        val referenceDate = LocalDate.now(clock.withZone(zone))
        val friday = when (referenceDate.dayOfWeek) {
            DayOfWeek.SATURDAY -> referenceDate.minusDays(1)
            DayOfWeek.SUNDAY -> referenceDate.minusDays(2)
            else -> {
                val daysUntilFriday = (DayOfWeek.FRIDAY.value - referenceDate.dayOfWeek.value + 7) % 7
                referenceDate.plusDays(daysUntilFriday.toLong())
            }
        }
        val start = friday.atTime(17, 0).atZone(zone).toInstant()
        val end = friday.plusDays(2).atTime(23, 59, 59).atZone(zone).toInstant()
        return start..end
    }

    private fun dayRange(date: LocalDate, zone: ZoneId): ClosedRange<Instant> {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)
        return start..end
    }

    /**
     * The effective end instant for an event whose [endAt] is missing — the
     * domain model has no explicit "all-day" flag, so a missing end time is
     * treated as lasting through the end of its own local start day. A
     * documented simplification (`HOME_FEED.md`), not a claim that the event
     * is actually still happening at 11:59 PM.
     */
    fun effectiveEndInstant(startAt: Instant, endAt: Instant?, zone: ZoneId): Instant =
        endAt ?: startAt.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)

    /**
     * True if `[startAt, effectiveEnd]` overlaps `[rangeStart, rangeEnd]` at
     * all — a plain interval-overlap check, which is what correctly handles
     * every case the spec calls out (overnight events crossing midnight,
     * multi-day events, a missing end time) without special-casing any of
     * them individually.
     */
    fun overlaps(
        startAt: Instant,
        endAt: Instant?,
        zone: ZoneId,
        rangeStart: Instant,
        rangeEnd: Instant,
    ): Boolean {
        val effectiveEnd = effectiveEndInstant(startAt, endAt, zone)
        return startAt <= rangeEnd && effectiveEnd >= rangeStart
    }

    /** The event's own timezone if present and valid, else [fallbackZone]
     * (the active discovery location's timezone) — never the bare device
     * timezone (APP_SPEC.md: "do not compare dates only using the device
     * timezone"). */
    fun zoneForEvent(eventTimezone: String?, fallbackZone: ZoneId): ZoneId =
        eventTimezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
}
