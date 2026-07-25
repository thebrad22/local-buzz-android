package com.localbuzz.app.domain.usecase.explore

/**
 * Every field defaults to "no restriction" so [activeCount] (the badge next
 * to the Filters button) only counts fields the user actually changed away
 * from their default. [category] is a raw ID string --
 * [com.localbuzz.app.domain.model.EventCategory.value] for events, a
 * free-form best-effort match for businesses (unchanged from `HOME_FEED.md`'s
 * documented category-matching limitation) -- Specials never match a
 * category (no field on that entity).
 *
 * The UI only *renders* a filter control when it's relevant to the currently
 * selected [resultTypes] ([eventsIncluded]/[specialsIncluded]/
 * [businessesIncluded]/[pricingApplies] below) -- "only show filters relevant
 * to the selected result types" -- and [activeCount] mirrors that same
 * relevance so a hidden, still-default-valued filter never inflates the
 * badge.
 */
data class ExploreFilters(
    val resultTypes: Set<ExploreResultType> = ExploreResultType.entries.toSet(),
    val category: String? = null,
    val dateFilter: ExploreDateFilter = ExploreDateFilter.Any,
    val radiusMiles: Int = DEFAULT_RADIUS_MILES,
    val priceFilter: ExplorePriceFilter = ExplorePriceFilter.Any,
    val familyFriendlyOnly: Boolean = false,
    val verifiedOnly: Boolean = false,
    val includeSourceBacked: Boolean = true,
    val openNowOnly: Boolean = false,
) {
    val eventsIncluded: Boolean get() = ExploreResultType.EVENTS in resultTypes
    val specialsIncluded: Boolean get() = ExploreResultType.SPECIALS in resultTypes
    val businessesIncluded: Boolean get() = ExploreResultType.BUSINESSES in resultTypes
    val pricingApplies: Boolean get() = eventsIncluded || specialsIncluded

    val activeCount: Int
        get() {
            var count = 0
            if (resultTypes != ExploreResultType.entries.toSet()) count++
            if (category != null) count++
            if (dateFilter != ExploreDateFilter.Any) count++
            if (radiusMiles != DEFAULT_RADIUS_MILES) count++
            if (priceFilter != ExplorePriceFilter.Any && pricingApplies) count++
            if (familyFriendlyOnly && eventsIncluded) count++
            if (verifiedOnly && (eventsIncluded || businessesIncluded)) count++
            if (!includeSourceBacked && eventsIncluded) count++
            if (openNowOnly && businessesIncluded) count++
            return count
        }

    companion object {
        const val DEFAULT_RADIUS_MILES = 25
        val PRESET_RADII_MILES = listOf(5, 10, 25, 50)
        const val MIN_RADIUS_MILES = 1
        const val MAX_RADIUS_MILES = 100
    }
}
