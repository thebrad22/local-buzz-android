package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.feature.home.model.FeedItem
import org.junit.Test
import java.time.Instant

class ExploreResultSorterTest {

    private val now = Instant.parse("2026-07-24T12:00:00Z")

    private fun eventItem(id: String, distanceMiles: Double, startAt: Instant, popularity: Double = 0.0, createdAt: Instant? = null) =
        FeedItem.EventItem(
            ExploreTestFixtures.event(id = id, startAt = startAt, popularityScore = popularity, createdAt = createdAt),
            distanceMiles,
            sponsored = false,
        )

    private fun businessItem(id: String, distanceMiles: Double, createdAt: Instant? = null) =
        FeedItem.BusinessItem(ExploreTestFixtures.business(id = id, createdAt = createdAt), distanceMiles)

    @Test
    fun `NEAREST sorts by distance ascending`() {
        val far = eventItem("far", 20.0, now.plusSeconds(3600))
        val near = eventItem("near", 1.0, now.plusSeconds(3600))
        val sorted = ExploreResultSorter.sort(listOf(far, near), ExploreSortOption.NEAREST, "", now, 25.0)
        assertThat(sorted.map { it.feedItemId }).containsExactly("event_near", "event_far").inOrder()
    }

    @Test
    fun `SOONEST sorts events by start time ascending and puts businesses (no date) last`() {
        val soon = eventItem("soon", 5.0, now.plusSeconds(3600))
        val later = eventItem("later", 5.0, now.plusSeconds(3600 * 24))
        val business = businessItem("biz", 5.0)
        val sorted = ExploreResultSorter.sort(listOf(later, business, soon), ExploreSortOption.SOONEST, "", now, 25.0)
        assertThat(sorted.map { it.feedItemId }).containsExactly("event_soon", "event_later", "business_biz").inOrder()
    }

    @Test
    fun `MOST_POPULAR sorts by popularity descending, businesses treated as zero`() {
        val popular = eventItem("popular", 5.0, now.plusSeconds(3600), popularity = 90.0)
        val unpopular = eventItem("unpopular", 5.0, now.plusSeconds(3600), popularity = 5.0)
        val business = businessItem("biz", 5.0)
        val sorted = ExploreResultSorter.sort(listOf(unpopular, business, popular), ExploreSortOption.MOST_POPULAR, "", now, 25.0)
        assertThat(sorted.map { it.feedItemId }).containsExactly("event_popular", "event_unpopular", "business_biz").inOrder()
    }

    @Test
    fun `NEWEST sorts by createdAt descending, missing createdAt sorts last`() {
        val newer = businessItem("newer", 5.0, createdAt = now.minusSeconds(3600))
        val older = businessItem("older", 5.0, createdAt = now.minusSeconds(3600L * 24 * 30))
        val noSignal = businessItem("nosignal", 5.0, createdAt = null)
        val sorted = ExploreResultSorter.sort(listOf(older, noSignal, newer), ExploreSortOption.NEWEST, "", now, 25.0)
        assertThat(sorted.map { it.feedItemId }).containsExactly("business_newer", "business_older", "business_nosignal").inOrder()
    }

    @Test
    fun `PRICE_LOW_TO_HIGH sorts events by cost ascending, unknown cost and businesses sort last`() {
        val cheap = FeedItem.EventItem(
            ExploreTestFixtures.event(id = "cheap", cost = com.localbuzz.app.domain.model.Cost(com.localbuzz.app.domain.model.CostType.FIXED, minAmount = 5.0)),
            5.0,
            false,
        )
        val pricey = FeedItem.EventItem(
            ExploreTestFixtures.event(id = "pricey", cost = com.localbuzz.app.domain.model.Cost(com.localbuzz.app.domain.model.CostType.FIXED, minAmount = 50.0)),
            5.0,
            false,
        )
        val unknownCost = FeedItem.EventItem(ExploreTestFixtures.event(id = "unknown", cost = null), 5.0, false)
        val sorted = ExploreResultSorter.sort(listOf(pricey, unknownCost, cheap), ExploreSortOption.PRICE_LOW_TO_HIGH, "", now, 25.0)
        assertThat(sorted.map { it.feedItemId }).containsExactly("event_cheap", "event_pricey", "event_unknown").inOrder()
    }

    @Test
    fun `RECOMMENDED sorting is deterministic for identical input`() {
        val items = listOf(eventItem("a", 3.0, now.plusSeconds(600)), businessItem("b", 8.0))
        val first = ExploreResultSorter.sort(items, ExploreSortOption.RECOMMENDED, "jazz", now, 25.0)
        val second = ExploreResultSorter.sort(items, ExploreSortOption.RECOMMENDED, "jazz", now, 25.0)
        assertThat(first.map { it.feedItemId }).isEqualTo(second.map { it.feedItemId })
    }
}
