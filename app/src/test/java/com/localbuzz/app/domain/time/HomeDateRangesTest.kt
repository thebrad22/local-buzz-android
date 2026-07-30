package com.localbuzz.app.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class HomeDateRangesTest {

    private val denver = ZoneId.of("America/Denver")

    private fun clockAt(iso: String): Clock = Clock.fixed(Instant.parse(iso), ZoneId.of("UTC"))

    @Test
    fun `today range spans local midnight to midnight in the given zone`() {
        // 2026-07-24 is a Friday; 18:00 UTC is noon in Denver (UTC-6, no DST at that date... actually MDT is UTC-6 in July).
        val clock = clockAt("2026-07-24T18:00:00Z")
        val range = HomeDateRanges.todayRange(clock, denver)

        val expectedStart = Instant.parse("2026-07-24T06:00:00Z") // 2026-07-24T00:00 MDT (UTC-6)
        val expectedEndExclusiveBoundary = Instant.parse("2026-07-25T06:00:00Z")

        assertThat(range.start).isEqualTo(expectedStart)
        assertThat(range.endInclusive).isLessThan(expectedEndExclusiveBoundary)
        assertThat(range.endInclusive.plusNanos(1)).isEqualTo(expectedEndExclusiveBoundary)
    }

    @Test
    fun `next 5 days range spans today through 4 days out in the given zone`() {
        // 2026-07-24 is a Friday; 18:00 UTC is noon in Denver (MDT, UTC-6).
        val clock = clockAt("2026-07-24T18:00:00Z")
        val range = HomeDateRanges.next5DaysRange(clock, denver)

        val expectedStart = Instant.parse("2026-07-24T06:00:00Z") // 2026-07-24T00:00 MDT
        val expectedEndExclusiveBoundary = Instant.parse("2026-07-29T06:00:00Z") // 2026-07-29T00:00 MDT (start of day 5)

        assertThat(range.start).isEqualTo(expectedStart)
        assertThat(range.endInclusive).isLessThan(expectedEndExclusiveBoundary)
        assertThat(range.endInclusive.plusNanos(1)).isEqualTo(expectedEndExclusiveBoundary)
    }

    @Test
    fun `weekend range on a Monday is the upcoming Friday through Sunday`() {
        // 2026-07-20 is a Monday.
        val clock = clockAt("2026-07-20T12:00:00Z")
        val range = HomeDateRanges.weekendRange(clock, denver)

        val expectedStart = Instant.parse("2026-07-24T23:00:00Z") // Friday 2026-07-24 17:00 MDT
        assertThat(range.start).isEqualTo(expectedStart)
    }

    @Test
    fun `weekend range on a Saturday is the already-started current weekend`() {
        // 2026-07-25 is a Saturday.
        val clock = clockAt("2026-07-25T12:00:00Z")
        val range = HomeDateRanges.weekendRange(clock, denver)

        val expectedStart = Instant.parse("2026-07-24T23:00:00Z") // still Friday 2026-07-24 17:00 MDT
        assertThat(range.start).isEqualTo(expectedStart)
    }

    @Test
    fun `weekend range on a Sunday is still the same current weekend`() {
        // 2026-07-26 is a Sunday.
        val clock = clockAt("2026-07-26T20:00:00Z")
        val range = HomeDateRanges.weekendRange(clock, denver)

        val expectedStart = Instant.parse("2026-07-24T23:00:00Z")
        assertThat(range.start).isEqualTo(expectedStart)
    }

    @Test
    fun `weekend range on a Friday starts today`() {
        // 2026-07-24 is a Friday.
        val clock = clockAt("2026-07-24T12:00:00Z")
        val range = HomeDateRanges.weekendRange(clock, denver)

        val expectedStart = Instant.parse("2026-07-24T23:00:00Z")
        assertThat(range.start).isEqualTo(expectedStart)
    }

    @Test
    fun `weekend range spans across a daylight-saving transition correctly`() {
        // US DST ends 2026-11-01 (first Sunday of November). Friday 2026-10-30 is
        // still MDT (UTC-6); by the time Sunday 2026-11-01 ends, the zone has
        // fallen back to MST (UTC-7). ZonedDateTime resolves this automatically.
        val clock = clockAt("2026-10-26T12:00:00Z") // a Monday before the transition
        val range = HomeDateRanges.weekendRange(clock, denver)

        val fridayStartMdt = Instant.parse("2026-10-30T23:00:00Z") // Fri 17:00 MDT (UTC-6)
        val sundayEndMst = Instant.parse("2026-11-02T06:59:59Z") // Sun 23:59:59 MST (UTC-7)

        assertThat(range.start).isEqualTo(fridayStartMdt)
        assertThat(range.endInclusive).isEqualTo(sundayEndMst)
    }

    @Test
    fun `effective end instant falls back to end of the start day when missing`() {
        val startAt = Instant.parse("2026-07-24T20:00:00Z") // 14:00 MDT
        val effectiveEnd = HomeDateRanges.effectiveEndInstant(startAt, null, denver)

        assertThat(effectiveEnd).isEqualTo(Instant.parse("2026-07-25T05:59:59.999999999Z"))
    }

    @Test
    fun `overlaps is true for an event that starts before midnight and ends after`() {
        val startAt = Instant.parse("2026-07-25T05:00:00Z") // 2026-07-24 23:00 MDT
        val endAt = Instant.parse("2026-07-25T08:00:00Z") // 2026-07-25 02:00 MDT
        val todayRange = HomeDateRanges.todayRange(Clock.fixed(startAt, ZoneId.of("UTC")), denver)

        assertThat(HomeDateRanges.overlaps(startAt, endAt, denver, todayRange.start, todayRange.endInclusive)).isTrue()
    }

    @Test
    fun `overlaps is false for an event entirely on a different day`() {
        val todayStart = Instant.parse("2026-07-24T06:00:00Z")
        val todayEnd = Instant.parse("2026-07-25T05:59:59Z")
        val farFutureStart = Instant.parse("2026-08-01T18:00:00Z")

        assertThat(HomeDateRanges.overlaps(farFutureStart, null, denver, todayStart, todayEnd)).isFalse()
    }

    @Test
    fun `zoneForEvent prefers the event timezone over the fallback`() {
        val zone = HomeDateRanges.zoneForEvent("America/New_York", denver)
        assertThat(zone).isEqualTo(ZoneId.of("America/New_York"))
    }

    @Test
    fun `zoneForEvent falls back when the event timezone is missing or invalid`() {
        assertThat(HomeDateRanges.zoneForEvent(null, denver)).isEqualTo(denver)
        assertThat(HomeDateRanges.zoneForEvent("not-a-zone", denver)).isEqualTo(denver)
    }
}
