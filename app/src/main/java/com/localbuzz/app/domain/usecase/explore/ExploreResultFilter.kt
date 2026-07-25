package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.time.HomeDateRanges
import com.localbuzz.app.feature.home.format.BusinessHoursCalculator
import com.localbuzz.app.feature.home.format.BusinessOpenState
import java.time.Clock
import java.time.ZoneId

/**
 * Pure in-memory predicates applied over an already geohash-bounded,
 * status-filtered Firestore batch ([ExploreSearchBundle]'s matches) --
 * mirrors `HOME_FEED.md` §2/§9's established precedent of doing date-window
 * and other secondary filtering client-side, since Firestore can't combine
 * a second range/equality filter with the geohash range filter (and this
 * document ordinarily also can't be re-indexed for full-text search) in one
 * query. Every function here is a total, crash-free predicate -- missing
 * data always resolves to "doesn't match" for a positive filter rather than
 * throwing.
 */
object ExploreResultFilter {

    fun matchesEventDate(event: Event, filter: ExploreDateFilter, fallbackZone: ZoneId, clock: Clock): Boolean {
        if (filter is ExploreDateFilter.Any) return true
        val zone = HomeDateRanges.zoneForEvent(event.timezone, fallbackZone)
        val range = rangeFor(filter, zone, clock) ?: return true
        return HomeDateRanges.overlaps(event.startAt, event.endAt, zone, range.start, range.endInclusive)
    }

    fun matchesSpecialDate(special: Special, filter: ExploreDateFilter, fallbackZone: ZoneId, clock: Clock): Boolean {
        if (filter is ExploreDateFilter.Any) return true
        val zone = special.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
        val range = rangeFor(filter, zone, clock) ?: return true
        return HomeDateRanges.overlaps(special.startsAt, special.expiresAt, zone, range.start, range.endInclusive)
    }

    private fun rangeFor(filter: ExploreDateFilter, zone: ZoneId, clock: Clock) = when (filter) {
        ExploreDateFilter.Any -> null
        ExploreDateFilter.Today -> HomeDateRanges.todayRange(clock, zone)
        ExploreDateFilter.Tomorrow -> ExploreDateRanges.tomorrowRange(clock, zone)
        ExploreDateFilter.Weekend -> HomeDateRanges.weekendRange(clock, zone)
        is ExploreDateFilter.CustomRange -> ExploreDateRanges.customRange(filter.startDate, filter.endDate, zone)
    }

    /** Effective price for filtering: the cheapest advertised amount, or
     * `null` when unknown/free (free is handled separately by [ExplorePriceFilter.Free]). */
    fun matchesEventPrice(cost: Cost?, filter: ExplorePriceFilter): Boolean = when (filter) {
        ExplorePriceFilter.Any -> true
        ExplorePriceFilter.Free -> cost?.type == CostType.FREE
        ExplorePriceFilter.Under25 -> priceUnder(cost?.minAmount, cost?.type, 25.0)
        ExplorePriceFilter.Under50 -> priceUnder(cost?.minAmount, cost?.type, 50.0)
        is ExplorePriceFilter.CustomRange -> priceInRange(cost?.minAmount, cost?.type, filter.minPrice, filter.maxPrice)
    }

    fun matchesSpecialPrice(originalPrice: Double?, offerPrice: Double?, filter: ExplorePriceFilter): Boolean {
        val effective = offerPrice ?: originalPrice
        return when (filter) {
            ExplorePriceFilter.Any -> true
            ExplorePriceFilter.Free -> effective != null && effective <= 0.0
            ExplorePriceFilter.Under25 -> effective != null && effective < 25.0
            ExplorePriceFilter.Under50 -> effective != null && effective < 50.0
            is ExplorePriceFilter.CustomRange -> {
                if (effective == null) return false
                (filter.minPrice == null || effective >= filter.minPrice) &&
                    (filter.maxPrice == null || effective <= filter.maxPrice)
            }
        }
    }

    private fun priceUnder(minAmount: Double?, type: CostType?, ceiling: Double): Boolean {
        if (type == CostType.FREE) return true
        return minAmount != null && minAmount < ceiling
    }

    private fun priceInRange(minAmount: Double?, type: CostType?, min: Double?, max: Double?): Boolean {
        if (type == CostType.FREE) return (min == null || min <= 0.0)
        if (minAmount == null) return false
        return (min == null || minAmount >= min) && (max == null || minAmount <= max)
    }

    fun matchesFamilyFriendly(event: Event, familyFriendlyOnly: Boolean): Boolean =
        !familyFriendlyOnly || event.familyFriendly == true

    fun matchesEventVerified(event: Event, verifiedOnly: Boolean): Boolean =
        !verifiedOnly || event.verificationStatus in TRULY_VERIFIED_EVENT_STATUSES

    fun matchesBusinessVerified(business: Business, verifiedOnly: Boolean): Boolean =
        !verifiedOnly || business.verificationStatus == BusinessVerificationStatus.VERIFIED

    /** When `includeSourceBacked` is false, externally-sourced/source-backed
     * events are excluded entirely -- a distinct toggle from [matchesEventVerified],
     * since "source-backed" is a provenance label, not a subset of "verified". */
    fun matchesSourceBacked(event: Event, includeSourceBacked: Boolean): Boolean =
        includeSourceBacked || event.verificationStatus != EventVerificationStatus.SOURCE_BACKED

    fun matchesOpenNow(business: Business, openNowOnly: Boolean, clock: Clock): Boolean =
        !openNowOnly || BusinessHoursCalculator.currentState(business.hours, clock) == BusinessOpenState.OPEN

    private val TRULY_VERIFIED_EVENT_STATUSES = setOf(
        EventVerificationStatus.BUSINESS_VERIFIED,
        EventVerificationStatus.ADMIN_VERIFIED,
    )
}
