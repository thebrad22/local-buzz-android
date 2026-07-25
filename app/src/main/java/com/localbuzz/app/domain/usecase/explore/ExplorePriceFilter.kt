package com.localbuzz.app.domain.usecase.explore

/** Any/Free/Under $25/Under $50/Custom range. Only relevant to Events and
 * Specials -- [com.localbuzz.app.domain.model.Business] has no price field. */
sealed interface ExplorePriceFilter {
    data object Any : ExplorePriceFilter
    data object Free : ExplorePriceFilter
    data object Under25 : ExplorePriceFilter
    data object Under50 : ExplorePriceFilter
    data class CustomRange(val minPrice: Double?, val maxPrice: Double?) : ExplorePriceFilter
}
