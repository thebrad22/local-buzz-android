package com.localbuzz.app.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.usecase.explore.ExploreDateFilter
import com.localbuzz.app.domain.usecase.explore.ExploreFilters
import com.localbuzz.app.domain.usecase.explore.ExplorePriceFilter
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.ExploreSortOption
import org.junit.Test
import java.time.LocalDate

class ExploreStateHandleStoreTest {

    @Test
    fun `restore returns null when nothing was ever saved`() {
        assertThat(ExploreStateHandleStore.restore(SavedStateHandle())).isNull()
    }

    @Test
    fun `save then restore round-trips search query, sort, and display mode`() {
        val handle = SavedStateHandle()
        ExploreStateHandleStore.save(handle, "jazz", ExploreFilters(), ExploreSortOption.NEAREST, ExploreDisplayMode.MAP)

        val restored = ExploreStateHandleStore.restore(handle)

        assertThat(restored).isNotNull()
        assertThat(restored!!.searchQuery).isEqualTo("jazz")
        assertThat(restored.sort).isEqualTo(ExploreSortOption.NEAREST)
        assertThat(restored.displayMode).isEqualTo(ExploreDisplayMode.MAP)
    }

    @Test
    fun `save then restore round-trips a custom date range`() {
        val handle = SavedStateHandle()
        val filters = ExploreFilters(dateFilter = ExploreDateFilter.CustomRange(LocalDate.parse("2026-08-01"), LocalDate.parse("2026-08-05")))
        ExploreStateHandleStore.save(handle, "", filters, ExploreSortOption.RECOMMENDED, ExploreDisplayMode.LIST)

        val restored = ExploreStateHandleStore.restore(handle)!!

        assertThat(restored.filters.dateFilter).isEqualTo(filters.dateFilter)
    }

    @Test
    fun `save then restore round-trips a custom price range`() {
        val handle = SavedStateHandle()
        val filters = ExploreFilters(priceFilter = ExplorePriceFilter.CustomRange(10.0, 50.0))
        ExploreStateHandleStore.save(handle, "", filters, ExploreSortOption.RECOMMENDED, ExploreDisplayMode.LIST)

        val restored = ExploreStateHandleStore.restore(handle)!!

        assertThat(restored.filters.priceFilter).isEqualTo(filters.priceFilter)
    }

    @Test
    fun `save then restore round-trips result types, category, radius, and toggles`() {
        val handle = SavedStateHandle()
        val filters = ExploreFilters(
            resultTypes = setOf(ExploreResultType.BUSINESSES),
            category = "food",
            radiusMiles = 10,
            familyFriendlyOnly = true,
            verifiedOnly = true,
            includeSourceBacked = false,
            openNowOnly = true,
        )
        ExploreStateHandleStore.save(handle, "", filters, ExploreSortOption.RECOMMENDED, ExploreDisplayMode.LIST)

        val restored = ExploreStateHandleStore.restore(handle)!!

        assertThat(restored.filters).isEqualTo(filters)
    }
}
