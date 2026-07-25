package com.localbuzz.app.domain.usecase.explore

/**
 * [appliesTo] is what lets the sort menu hide options that make no sense for
 * the currently-selected result types (e.g. [PRICE_LOW_TO_HIGH] never shows
 * for a Businesses-only search, since [com.localbuzz.app.domain.model.Business]
 * has no price field) -- "do not show event-only sorting for business-only
 * results".
 */
enum class ExploreSortOption(val label: String, val appliesTo: Set<ExploreResultType>) {
    RECOMMENDED("Recommended", ExploreResultType.entries.toSet()),
    SOONEST("Soonest", setOf(ExploreResultType.EVENTS, ExploreResultType.SPECIALS)),
    NEAREST("Nearest", ExploreResultType.entries.toSet()),
    MOST_POPULAR("Most Popular", ExploreResultType.entries.toSet()),
    NEWEST("Newest", ExploreResultType.entries.toSet()),
    PRICE_LOW_TO_HIGH("Price: Low to High", setOf(ExploreResultType.EVENTS, ExploreResultType.SPECIALS));

    companion object {
        fun availableFor(resultTypes: Set<ExploreResultType>): List<ExploreSortOption> =
            entries.filter { option -> option.appliesTo.any { it in resultTypes } }
    }
}
