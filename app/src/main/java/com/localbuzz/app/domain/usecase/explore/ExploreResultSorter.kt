package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.feature.home.model.FeedItem
import java.time.Instant

/**
 * One comparator per [ExploreSortOption] over the combined, already-filtered
 * result list. A field a given item type doesn't have (e.g. a Business has
 * no date for [ExploreSortOption.SOONEST]) always sorts that item after
 * every item that does have the field -- never crashes, never silently
 * misplaces null-bearing items ahead of real values.
 */
object ExploreResultSorter {
    fun sort(
        items: List<FeedItem>,
        sort: ExploreSortOption,
        normalizedQuery: String,
        now: Instant,
        radiusMiles: Double,
    ): List<FeedItem> = when (sort) {
        ExploreSortOption.RECOMMENDED ->
            items.sortedByDescending { ExploreRelevanceScorer.score(it, radiusMiles, normalizedQuery, now) }
        ExploreSortOption.NEAREST -> items.sortedBy { it.distanceMiles }
        ExploreSortOption.SOONEST -> items.sortedWith(
            compareBy<FeedItem> { soonestInstant(it) == null }.thenBy { soonestInstant(it) ?: Instant.MAX },
        )
        ExploreSortOption.MOST_POPULAR -> items.sortedByDescending { popularity(it) }
        ExploreSortOption.NEWEST -> items.sortedWith(
            compareBy<FeedItem> { createdAt(it) == null }.thenByDescending { createdAt(it) ?: Instant.EPOCH },
        )
        ExploreSortOption.PRICE_LOW_TO_HIGH -> items.sortedWith(
            compareBy<FeedItem> { price(it) == null }.thenBy { price(it) ?: Double.MAX_VALUE },
        )
    }

    private fun soonestInstant(item: FeedItem): Instant? = when (item) {
        is FeedItem.EventItem -> item.event.startAt
        is FeedItem.SpecialItem -> item.special.expiresAt
        is FeedItem.BusinessItem -> null
    }

    private fun popularity(item: FeedItem): Double = when (item) {
        is FeedItem.EventItem -> item.event.popularityScore
        is FeedItem.SpecialItem -> item.special.popularityScore
        is FeedItem.BusinessItem -> 0.0
    }

    private fun createdAt(item: FeedItem): Instant? = when (item) {
        is FeedItem.EventItem -> item.event.createdAt
        is FeedItem.SpecialItem -> item.special.createdAt
        is FeedItem.BusinessItem -> item.business.createdAt
    }

    private fun price(item: FeedItem): Double? = when (item) {
        is FeedItem.EventItem -> item.event.cost?.minAmount
        is FeedItem.SpecialItem -> item.special.offerPrice ?: item.special.originalPrice
        is FeedItem.BusinessItem -> null
    }
}
