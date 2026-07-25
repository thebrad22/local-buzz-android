package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.feature.home.model.FeedItem
import java.time.Clock
import java.time.ZoneId

/**
 * Pure filter+sort step over an already-fetched [ExploreSearchBundle] --
 * deliberately separate from [SearchAndFilterExploreResultsUseCase] (which
 * also performs the network fetch) so a change that only affects in-memory
 * filtering/sorting (sort option, price/date/family/verified/open-now/
 * source-backed toggles, the text query itself) can be re-applied to an
 * already-fetched batch with **no new Firestore query** -- only a change
 * that affects what's actually fetched (result types, category, radius, or
 * a new destination) needs [SearchAndFilterExploreResultsUseCase] to run
 * again. This is what makes `ExploreViewModel`'s sort/quick-filter changes
 * feel instant.
 */
object ExploreResultsBuilder {
    fun build(bundle: ExploreSearchBundle, query: ExploreSearchQuery, zone: ZoneId, clock: Clock): ExploreResultsOutcome {
        val normalizedQuery = QueryNormalizer.normalize(query.searchText)
        val filters = query.filters

        val eventsSuccess = bundle.events as? DomainResult.Success<NearbyQueryPage<Event>>
        val specialsSuccess = bundle.specials as? DomainResult.Success<NearbyQueryPage<Special>>
        val businessesSuccess = bundle.businesses as? DomainResult.Success<NearbyQueryPage<Business>>

        val filteredEvents = eventsSuccess?.value?.matches.orEmpty().filter { match ->
            val event = match.item
            QueryNormalizer.matches(event.normalizedTitle, normalizedQuery) &&
                ExploreResultFilter.matchesEventDate(event, filters.dateFilter, zone, clock) &&
                ExploreResultFilter.matchesEventPrice(event.cost, filters.priceFilter) &&
                ExploreResultFilter.matchesFamilyFriendly(event, filters.familyFriendlyOnly) &&
                ExploreResultFilter.matchesEventVerified(event, filters.verifiedOnly) &&
                ExploreResultFilter.matchesSourceBacked(event, filters.includeSourceBacked)
        }
        val filteredSpecials = specialsSuccess?.value?.matches.orEmpty().filter { match ->
            val special = match.item
            QueryNormalizer.matches(special.normalizedTitle, normalizedQuery) &&
                ExploreResultFilter.matchesSpecialDate(special, filters.dateFilter, zone, clock) &&
                ExploreResultFilter.matchesSpecialPrice(special.originalPrice, special.offerPrice, filters.priceFilter)
        }
        val filteredBusinesses = businessesSuccess?.value?.matches.orEmpty().filter { match ->
            val business = match.item
            QueryNormalizer.matches(business.normalizedName, normalizedQuery) &&
                ExploreResultFilter.matchesBusinessVerified(business, filters.verifiedOnly) &&
                ExploreResultFilter.matchesOpenNow(business, filters.openNowOnly, clock)
        }

        val combined = buildList {
            if (filters.eventsIncluded) {
                filteredEvents.forEach { add(FeedItem.EventItem(it.item, it.distanceMiles, it.item.sponsored)) }
            }
            if (filters.specialsIncluded) {
                filteredSpecials.forEach { add(FeedItem.SpecialItem(it.item, it.distanceMiles, it.item.sponsored)) }
            }
            if (filters.businessesIncluded) {
                filteredBusinesses.forEach { add(FeedItem.BusinessItem(it.item, it.distanceMiles)) }
            }
        }
        val now = clock.instant()
        val sorted = ExploreResultSorter.sort(combined, query.sort, normalizedQuery, now, filters.radiusMiles.toDouble())

        return ExploreResultsOutcome(
            items = sorted,
            eventsState = fetchState(filters.eventsIncluded, eventsSuccess, bundle.events, query.limitPerType),
            specialsState = fetchState(filters.specialsIncluded, specialsSuccess, bundle.specials, query.limitPerType),
            businessesState = fetchState(filters.businessesIncluded, businessesSuccess, bundle.businesses, query.limitPerType),
        )
    }

    private fun <T> fetchState(
        requested: Boolean,
        success: DomainResult.Success<NearbyQueryPage<T>>?,
        result: DomainResult<NearbyQueryPage<T>>?,
        limitPerType: Int,
    ): ExploreTypeFetchState {
        if (!requested) {
            return ExploreTypeFetchState(requested = false, succeeded = false, isFromCache = false, hasMore = false)
        }
        val failure = result as? DomainResult.Failure
        return ExploreTypeFetchState(
            requested = true,
            succeeded = success != null,
            isFromCache = success?.value?.isFromCache ?: false,
            hasMore = (success?.value?.matches?.size ?: 0) >= limitPerType,
            error = failure?.error,
        )
    }
}
