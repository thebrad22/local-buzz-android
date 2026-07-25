package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SourceType
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ExploreResultFilterTest {

    private val denver = ZoneId.of("America/Denver")
    private fun clockAt(iso: String): Clock = Clock.fixed(Instant.parse(iso), ZoneId.of("UTC"))

    // ---- Date boundaries ----

    @Test
    fun `Any date filter matches every event regardless of start time`() {
        val event = ExploreTestFixtures.event(startAt = Instant.parse("2030-01-01T00:00:00Z"))
        val clock = clockAt("2026-07-24T18:00:00Z")
        assertThat(ExploreResultFilter.matchesEventDate(event, ExploreDateFilter.Any, denver, clock)).isTrue()
    }

    @Test
    fun `Today matches an event starting today in the active zone, not one starting tomorrow`() {
        // 2026-07-24T18:00Z is 2026-07-24 noon MDT (Denver, UTC-6 in July).
        val clock = clockAt("2026-07-24T18:00:00Z")
        val todayEvent = ExploreTestFixtures.event(startAt = Instant.parse("2026-07-24T20:00:00Z")) // 14:00 MDT
        val tomorrowEvent = ExploreTestFixtures.event(startAt = Instant.parse("2026-07-25T20:00:00Z"))

        assertThat(ExploreResultFilter.matchesEventDate(todayEvent, ExploreDateFilter.Today, denver, clock)).isTrue()
        assertThat(ExploreResultFilter.matchesEventDate(tomorrowEvent, ExploreDateFilter.Today, denver, clock)).isFalse()
    }

    @Test
    fun `Tomorrow matches an event starting the next local day, not today`() {
        val clock = clockAt("2026-07-24T18:00:00Z")
        val tomorrowEvent = ExploreTestFixtures.event(startAt = Instant.parse("2026-07-25T20:00:00Z"))
        val todayEvent = ExploreTestFixtures.event(startAt = Instant.parse("2026-07-24T20:00:00Z"))

        assertThat(ExploreResultFilter.matchesEventDate(tomorrowEvent, ExploreDateFilter.Tomorrow, denver, clock)).isTrue()
        assertThat(ExploreResultFilter.matchesEventDate(todayEvent, ExploreDateFilter.Tomorrow, denver, clock)).isFalse()
    }

    @Test
    fun `Weekend matches an event during the upcoming Friday-through-Sunday window`() {
        // 2026-07-20 is a Monday; the upcoming weekend starts Friday 2026-07-24 17:00 MDT.
        val clock = clockAt("2026-07-20T12:00:00Z")
        val weekendEvent = ExploreTestFixtures.event(startAt = Instant.parse("2026-07-25T20:00:00Z")) // Saturday
        val midweekEvent = ExploreTestFixtures.event(startAt = Instant.parse("2026-07-22T20:00:00Z")) // Wednesday

        assertThat(ExploreResultFilter.matchesEventDate(weekendEvent, ExploreDateFilter.Weekend, denver, clock)).isTrue()
        assertThat(ExploreResultFilter.matchesEventDate(midweekEvent, ExploreDateFilter.Weekend, denver, clock)).isFalse()
    }

    @Test
    fun `Custom range matches an event whose start falls within the range, inclusive`() {
        val clock = clockAt("2026-07-24T18:00:00Z")
        val filter = ExploreDateFilter.CustomRange(LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-05"))
        val inRange = ExploreTestFixtures.event(startAt = Instant.parse("2026-08-03T18:00:00Z"))
        val outOfRange = ExploreTestFixtures.event(startAt = Instant.parse("2026-08-10T18:00:00Z"))

        assertThat(ExploreResultFilter.matchesEventDate(inRange, filter, denver, clock)).isTrue()
        assertThat(ExploreResultFilter.matchesEventDate(outOfRange, filter, denver, clock)).isFalse()
    }

    @Test
    fun `an event's own timezone wins over the active location's zone for date filtering`() {
        // At 2026-07-24T05:00Z, New York (UTC-4) has already rolled over to
        // 2026-07-24 as "today", but Denver (UTC-6) is still on 2026-07-23 --
        // a 2-hour window where the two zones disagree about what "today" is.
        val clock = clockAt("2026-07-24T05:00:00Z")
        val eventInNewYorkZone = ExploreTestFixtures.event(
            timezone = "America/New_York",
            startAt = Instant.parse("2026-07-24T10:00:00Z"), // 06:00 EDT on 2026-07-24 -- NY's "today", not Denver's
        )
        // If Denver's (fallback) zone were used instead of the event's own zone, this would resolve
        // to false, since Denver's "today" at this clock reading is still 2026-07-23.
        assertThat(ExploreResultFilter.matchesEventDate(eventInNewYorkZone, ExploreDateFilter.Today, denver, clock)).isTrue()
    }

    @Test
    fun `special date filtering uses its startsAt through expiresAt window directly`() {
        val clock = clockAt("2026-07-24T18:00:00Z")
        val activeToday = ExploreTestFixtures.special(
            startsAt = Instant.parse("2026-07-01T00:00:00Z"),
            expiresAt = Instant.parse("2026-08-01T00:00:00Z"),
        )
        val expiredAlready = ExploreTestFixtures.special(
            startsAt = Instant.parse("2026-01-01T00:00:00Z"),
            expiresAt = Instant.parse("2026-02-01T00:00:00Z"),
        )
        assertThat(ExploreResultFilter.matchesSpecialDate(activeToday, ExploreDateFilter.Today, denver, clock)).isTrue()
        assertThat(ExploreResultFilter.matchesSpecialDate(expiredAlready, ExploreDateFilter.Today, denver, clock)).isFalse()
    }

    // ---- Price ----

    @Test
    fun `Free price filter only matches events whose cost type is FREE`() {
        val free = ExploreTestFixtures.event(cost = Cost(type = CostType.FREE))
        val paid = ExploreTestFixtures.event(cost = Cost(type = CostType.FIXED, minAmount = 10.0))
        assertThat(ExploreResultFilter.matchesEventPrice(free.cost, ExplorePriceFilter.Free)).isTrue()
        assertThat(ExploreResultFilter.matchesEventPrice(paid.cost, ExplorePriceFilter.Free)).isFalse()
    }

    @Test
    fun `Under25 matches a free event and a cheaper-than-25 event, not a pricier one`() {
        val free = Cost(type = CostType.FREE)
        val cheap = Cost(type = CostType.FIXED, minAmount = 15.0)
        val expensive = Cost(type = CostType.FIXED, minAmount = 30.0)
        assertThat(ExploreResultFilter.matchesEventPrice(free, ExplorePriceFilter.Under25)).isTrue()
        assertThat(ExploreResultFilter.matchesEventPrice(cheap, ExplorePriceFilter.Under25)).isTrue()
        assertThat(ExploreResultFilter.matchesEventPrice(expensive, ExplorePriceFilter.Under25)).isFalse()
    }

    @Test
    fun `unknown cost never matches a bounded price filter`() {
        assertThat(ExploreResultFilter.matchesEventPrice(null, ExplorePriceFilter.Under25)).isFalse()
        assertThat(ExploreResultFilter.matchesEventPrice(null, ExplorePriceFilter.Free)).isFalse()
        assertThat(ExploreResultFilter.matchesEventPrice(null, ExplorePriceFilter.Any)).isTrue()
    }

    @Test
    fun `special price uses the offer price when present, else the original price`() {
        assertThat(ExploreResultFilter.matchesSpecialPrice(originalPrice = 40.0, offerPrice = 20.0, filter = ExplorePriceFilter.Under25)).isTrue()
        assertThat(ExploreResultFilter.matchesSpecialPrice(originalPrice = 40.0, offerPrice = null, filter = ExplorePriceFilter.Under25)).isFalse()
    }

    @Test
    fun `custom price range validates both bounds when provided`() {
        val filter = ExplorePriceFilter.CustomRange(minPrice = 10.0, maxPrice = 20.0)
        assertThat(ExploreResultFilter.matchesEventPrice(Cost(type = CostType.FIXED, minAmount = 15.0), filter)).isTrue()
        assertThat(ExploreResultFilter.matchesEventPrice(Cost(type = CostType.FIXED, minAmount = 25.0), filter)).isFalse()
        assertThat(ExploreResultFilter.matchesEventPrice(Cost(type = CostType.FIXED, minAmount = 5.0), filter)).isFalse()
    }

    // ---- Family friendly / verified / source-backed ----

    @Test
    fun `family friendly filter passes through when off, restricts when on`() {
        val familyEvent = ExploreTestFixtures.event(familyFriendly = true)
        val nonFamilyEvent = ExploreTestFixtures.event(familyFriendly = false)
        val unknownEvent = ExploreTestFixtures.event(familyFriendly = null)

        assertThat(ExploreResultFilter.matchesFamilyFriendly(nonFamilyEvent, familyFriendlyOnly = false)).isTrue()
        assertThat(ExploreResultFilter.matchesFamilyFriendly(familyEvent, familyFriendlyOnly = true)).isTrue()
        assertThat(ExploreResultFilter.matchesFamilyFriendly(nonFamilyEvent, familyFriendlyOnly = true)).isFalse()
        assertThat(ExploreResultFilter.matchesFamilyFriendly(unknownEvent, familyFriendlyOnly = true)).isFalse()
    }

    @Test
    fun `verified-only accepts business- and admin-verified events but not source-backed or unverified`() {
        val businessVerified = ExploreTestFixtures.event(verificationStatus = EventVerificationStatus.BUSINESS_VERIFIED)
        val adminVerified = ExploreTestFixtures.event(verificationStatus = EventVerificationStatus.ADMIN_VERIFIED)
        val sourceBacked = ExploreTestFixtures.event(verificationStatus = EventVerificationStatus.SOURCE_BACKED)
        val unverified = ExploreTestFixtures.event(verificationStatus = EventVerificationStatus.UNVERIFIED)

        assertThat(ExploreResultFilter.matchesEventVerified(businessVerified, verifiedOnly = true)).isTrue()
        assertThat(ExploreResultFilter.matchesEventVerified(adminVerified, verifiedOnly = true)).isTrue()
        assertThat(ExploreResultFilter.matchesEventVerified(sourceBacked, verifiedOnly = true)).isFalse()
        assertThat(ExploreResultFilter.matchesEventVerified(unverified, verifiedOnly = true)).isFalse()
    }

    @Test
    fun `business verified-only only accepts BusinessVerificationStatus VERIFIED`() {
        val verified = ExploreTestFixtures.business(verificationStatus = BusinessVerificationStatus.VERIFIED)
        val pending = ExploreTestFixtures.business(verificationStatus = BusinessVerificationStatus.PENDING)
        assertThat(ExploreResultFilter.matchesBusinessVerified(verified, verifiedOnly = true)).isTrue()
        assertThat(ExploreResultFilter.matchesBusinessVerified(pending, verifiedOnly = true)).isFalse()
    }

    @Test
    fun `excluding source-backed listings only excludes SOURCE_BACKED events, not others`() {
        val sourceBacked = ExploreTestFixtures.event(verificationStatus = EventVerificationStatus.SOURCE_BACKED)
        val unverified = ExploreTestFixtures.event(verificationStatus = EventVerificationStatus.UNVERIFIED)

        assertThat(ExploreResultFilter.matchesSourceBacked(sourceBacked, includeSourceBacked = false)).isFalse()
        assertThat(ExploreResultFilter.matchesSourceBacked(unverified, includeSourceBacked = false)).isTrue()
        assertThat(ExploreResultFilter.matchesSourceBacked(sourceBacked, includeSourceBacked = true)).isTrue()
    }

    // ---- Open now ----

    @Test
    fun `open-now matches a business currently within its hours, in its own timezone`() {
        val hours = BusinessHours(
            timezone = "America/Denver",
            weekly = mapOf("friday" to DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00")))),
        )
        val openBusiness = ExploreTestFixtures.business(hours = hours)
        // 2026-07-24 is a Friday; 18:00 UTC is noon MDT.
        val clock = clockAt("2026-07-24T18:00:00Z")

        assertThat(ExploreResultFilter.matchesOpenNow(openBusiness, openNowOnly = true, clock)).isTrue()
    }

    @Test
    fun `open-now excludes a business outside its hours or with no hours data`() {
        val hours = BusinessHours(
            timezone = "America/Denver",
            weekly = mapOf("friday" to DayHours(closed = true)),
        )
        val closedBusiness = ExploreTestFixtures.business(hours = hours)
        val noHoursBusiness = ExploreTestFixtures.business(hours = null)
        val clock = clockAt("2026-07-24T18:00:00Z")

        assertThat(ExploreResultFilter.matchesOpenNow(closedBusiness, openNowOnly = true, clock)).isFalse()
        assertThat(ExploreResultFilter.matchesOpenNow(noHoursBusiness, openNowOnly = true, clock)).isFalse()
    }

    @Test
    fun `open-now is a no-op filter when not requested`() {
        val noHoursBusiness = ExploreTestFixtures.business(hours = null)
        val clock = clockAt("2026-07-24T18:00:00Z")
        assertThat(ExploreResultFilter.matchesOpenNow(noHoursBusiness, openNowOnly = false, clock)).isTrue()
    }
}
