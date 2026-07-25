package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExploreFiltersTest {

    @Test
    fun `default filters have zero active count`() {
        assertThat(ExploreFilters().activeCount).isEqualTo(0)
    }

    @Test
    fun `narrowing result types counts as one active filter`() {
        val filters = ExploreFilters(resultTypes = setOf(ExploreResultType.EVENTS))
        assertThat(filters.activeCount).isEqualTo(1)
    }

    @Test
    fun `a non-default radius counts as one active filter`() {
        assertThat(ExploreFilters(radiusMiles = 10).activeCount).isEqualTo(1)
    }

    @Test
    fun `family-friendly only counts when events are included`() {
        // Isolate family-friendly's own contribution via a delta -- resultTypes itself is also an
        // active filter once narrowed, so comparing absolute counts across different resultTypes
        // would confound the two.
        val defaultWithFamily = ExploreFilters(familyFriendlyOnly = true)
        val defaultWithoutFamily = ExploreFilters()
        assertThat(defaultWithFamily.activeCount - defaultWithoutFamily.activeCount).isEqualTo(1)

        val businessesOnlyWithFamily = ExploreFilters(resultTypes = setOf(ExploreResultType.BUSINESSES), familyFriendlyOnly = true)
        val businessesOnlyWithoutFamily = ExploreFilters(resultTypes = setOf(ExploreResultType.BUSINESSES))
        // familyFriendlyOnly is irrelevant to a businesses-only search -- toggling it changes
        // nothing, matching "only show filters relevant to the selected result types".
        assertThat(businessesOnlyWithFamily.activeCount).isEqualTo(businessesOnlyWithoutFamily.activeCount)
    }

    @Test
    fun `open-now only counts when businesses are included`() {
        val businessesOnlyWithOpenNow = ExploreFilters(resultTypes = setOf(ExploreResultType.BUSINESSES), openNowOnly = true)
        val businessesOnlyWithoutOpenNow = ExploreFilters(resultTypes = setOf(ExploreResultType.BUSINESSES))
        assertThat(businessesOnlyWithOpenNow.activeCount - businessesOnlyWithoutOpenNow.activeCount).isEqualTo(1)

        val eventsOnlyWithOpenNow = ExploreFilters(resultTypes = setOf(ExploreResultType.EVENTS), openNowOnly = true)
        val eventsOnlyWithoutOpenNow = ExploreFilters(resultTypes = setOf(ExploreResultType.EVENTS))
        assertThat(eventsOnlyWithOpenNow.activeCount).isEqualTo(eventsOnlyWithoutOpenNow.activeCount)
    }

    @Test
    fun `price filter only counts when events or specials are included`() {
        val eventsOnlyWithPrice = ExploreFilters(resultTypes = setOf(ExploreResultType.EVENTS), priceFilter = ExplorePriceFilter.Free)
        val eventsOnlyWithoutPrice = ExploreFilters(resultTypes = setOf(ExploreResultType.EVENTS))
        assertThat(eventsOnlyWithPrice.activeCount - eventsOnlyWithoutPrice.activeCount).isEqualTo(1)

        val businessesOnlyWithPrice = ExploreFilters(resultTypes = setOf(ExploreResultType.BUSINESSES), priceFilter = ExplorePriceFilter.Free)
        val businessesOnlyWithoutPrice = ExploreFilters(resultTypes = setOf(ExploreResultType.BUSINESSES))
        assertThat(businessesOnlyWithPrice.activeCount).isEqualTo(businessesOnlyWithoutPrice.activeCount)
    }

    @Test
    fun `multiple simultaneous non-default filters accumulate`() {
        val filters = ExploreFilters(
            category = "food",
            dateFilter = ExploreDateFilter.Today,
            radiusMiles = 10,
            verifiedOnly = true,
        )
        assertThat(filters.activeCount).isEqualTo(4)
    }

    @Test
    fun `sort options relevant to businesses-only exclude event-only sorting`() {
        val available = ExploreSortOption.availableFor(setOf(ExploreResultType.BUSINESSES))
        assertThat(available).doesNotContain(ExploreSortOption.SOONEST)
        assertThat(available).doesNotContain(ExploreSortOption.PRICE_LOW_TO_HIGH)
        assertThat(available).contains(ExploreSortOption.RECOMMENDED)
        assertThat(available).contains(ExploreSortOption.NEAREST)
    }

    @Test
    fun `sort options for events include soonest and price`() {
        val available = ExploreSortOption.availableFor(setOf(ExploreResultType.EVENTS))
        assertThat(available).contains(ExploreSortOption.SOONEST)
        assertThat(available).contains(ExploreSortOption.PRICE_LOW_TO_HIGH)
    }
}
