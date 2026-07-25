package com.localbuzz.app.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.localbuzz.app.domain.usecase.explore.ExploreDateFilter
import com.localbuzz.app.domain.usecase.explore.ExploreFilters
import com.localbuzz.app.domain.usecase.explore.ExplorePriceFilter
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.ExploreSortOption
import java.time.LocalDate

/**
 * Persists Explore's search query/filters/sort/display-mode into
 * [SavedStateHandle] -- a plain `Bundle` under the hood, so this survives
 * both ordinary back/forward navigation *and* process recreation (the OS
 * killing the app in the background and later restoring it), unlike a bare
 * in-memory `StateFlow`. Only primitive values are stored, matching this
 * codebase's "domain models never touch a serialization framework"
 * convention -- no `@Serializable` was added to any type in
 * `domain.usecase.explore`.
 */
object ExploreStateHandleStore {
    private const val KEY_SEARCH_QUERY = "explore_search_query"
    private const val KEY_RESULT_TYPES = "explore_result_types"
    private const val KEY_CATEGORY = "explore_category"
    private const val KEY_DATE_FILTER = "explore_date_filter"
    private const val KEY_DATE_START = "explore_date_start"
    private const val KEY_DATE_END = "explore_date_end"
    private const val KEY_RADIUS = "explore_radius"
    private const val KEY_PRICE_FILTER = "explore_price_filter"
    private const val KEY_PRICE_MIN = "explore_price_min"
    private const val KEY_PRICE_MAX = "explore_price_max"
    private const val KEY_FAMILY = "explore_family"
    private const val KEY_VERIFIED = "explore_verified"
    private const val KEY_SOURCE_BACKED = "explore_source_backed"
    private const val KEY_OPEN_NOW = "explore_open_now"
    private const val KEY_SORT = "explore_sort"
    private const val KEY_DISPLAY_MODE = "explore_display_mode"

    fun save(
        handle: SavedStateHandle,
        searchQuery: String,
        filters: ExploreFilters,
        sort: ExploreSortOption,
        displayMode: ExploreDisplayMode,
    ) {
        handle[KEY_SEARCH_QUERY] = searchQuery
        handle[KEY_RESULT_TYPES] = filters.resultTypes.map { it.name }
        handle[KEY_CATEGORY] = filters.category
        val (dateType, start, end) = filters.dateFilter.encode()
        handle[KEY_DATE_FILTER] = dateType
        handle[KEY_DATE_START] = start
        handle[KEY_DATE_END] = end
        handle[KEY_RADIUS] = filters.radiusMiles
        val (priceType, min, max) = filters.priceFilter.encode()
        handle[KEY_PRICE_FILTER] = priceType
        handle[KEY_PRICE_MIN] = min
        handle[KEY_PRICE_MAX] = max
        handle[KEY_FAMILY] = filters.familyFriendlyOnly
        handle[KEY_VERIFIED] = filters.verifiedOnly
        handle[KEY_SOURCE_BACKED] = filters.includeSourceBacked
        handle[KEY_OPEN_NOW] = filters.openNowOnly
        handle[KEY_SORT] = sort.name
        handle[KEY_DISPLAY_MODE] = displayMode.name
    }

    fun restore(handle: SavedStateHandle): Restored? {
        val resultTypeNames = handle.get<List<String>>(KEY_RESULT_TYPES) ?: return null
        val resultTypes = resultTypeNames.mapNotNull { name -> ExploreResultType.entries.firstOrNull { it.name == name } }.toSet()
        if (resultTypes.isEmpty()) return null
        val dateFilter = decodeDateFilter(
            handle.get<String>(KEY_DATE_FILTER),
            handle.get<String>(KEY_DATE_START),
            handle.get<String>(KEY_DATE_END),
        )
        val priceFilter = decodePriceFilter(
            handle.get<String>(KEY_PRICE_FILTER),
            handle.get<Double>(KEY_PRICE_MIN),
            handle.get<Double>(KEY_PRICE_MAX),
        )
        val filters = ExploreFilters(
            resultTypes = resultTypes,
            category = handle.get<String>(KEY_CATEGORY),
            dateFilter = dateFilter,
            radiusMiles = handle.get<Int>(KEY_RADIUS) ?: ExploreFilters.DEFAULT_RADIUS_MILES,
            priceFilter = priceFilter,
            familyFriendlyOnly = handle.get<Boolean>(KEY_FAMILY) ?: false,
            verifiedOnly = handle.get<Boolean>(KEY_VERIFIED) ?: false,
            includeSourceBacked = handle.get<Boolean>(KEY_SOURCE_BACKED) ?: true,
            openNowOnly = handle.get<Boolean>(KEY_OPEN_NOW) ?: false,
        )
        val sort = handle.get<String>(KEY_SORT)?.let { name -> ExploreSortOption.entries.firstOrNull { it.name == name } }
            ?: ExploreSortOption.RECOMMENDED
        val displayMode = handle.get<String>(KEY_DISPLAY_MODE)
            ?.let { name -> ExploreDisplayMode.entries.firstOrNull { it.name == name } }
            ?: ExploreDisplayMode.LIST
        val searchQuery = handle.get<String>(KEY_SEARCH_QUERY) ?: ""
        return Restored(searchQuery, filters, sort, displayMode)
    }

    data class Restored(
        val searchQuery: String,
        val filters: ExploreFilters,
        val sort: ExploreSortOption,
        val displayMode: ExploreDisplayMode,
    )

    private fun ExploreDateFilter.encode(): Triple<String, String?, String?> = when (this) {
        ExploreDateFilter.Any -> Triple("ANY", null, null)
        ExploreDateFilter.Today -> Triple("TODAY", null, null)
        ExploreDateFilter.Tomorrow -> Triple("TOMORROW", null, null)
        ExploreDateFilter.Weekend -> Triple("WEEKEND", null, null)
        is ExploreDateFilter.CustomRange -> Triple("CUSTOM", startDate.toString(), endDate.toString())
    }

    private fun decodeDateFilter(type: String?, start: String?, end: String?): ExploreDateFilter = when (type) {
        "TODAY" -> ExploreDateFilter.Today
        "TOMORROW" -> ExploreDateFilter.Tomorrow
        "WEEKEND" -> ExploreDateFilter.Weekend
        "CUSTOM" -> {
            val startDate = start?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val endDate = end?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (startDate != null && endDate != null) ExploreDateFilter.CustomRange(startDate, endDate) else ExploreDateFilter.Any
        }
        else -> ExploreDateFilter.Any
    }

    private fun ExplorePriceFilter.encode(): Triple<String, Double?, Double?> = when (this) {
        ExplorePriceFilter.Any -> Triple("ANY", null, null)
        ExplorePriceFilter.Free -> Triple("FREE", null, null)
        ExplorePriceFilter.Under25 -> Triple("UNDER25", null, null)
        ExplorePriceFilter.Under50 -> Triple("UNDER50", null, null)
        is ExplorePriceFilter.CustomRange -> Triple("CUSTOM", minPrice, maxPrice)
    }

    private fun decodePriceFilter(type: String?, min: Double?, max: Double?): ExplorePriceFilter = when (type) {
        "FREE" -> ExplorePriceFilter.Free
        "UNDER25" -> ExplorePriceFilter.Under25
        "UNDER50" -> ExplorePriceFilter.Under50
        "CUSTOM" -> ExplorePriceFilter.CustomRange(min, max)
        else -> ExplorePriceFilter.Any
    }
}
