package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.model.GeoLocation

data class ExploreSearchQuery(
    val searchText: String,
    val filters: ExploreFilters,
    val sort: ExploreSortOption,
    val center: GeoLocation,
    val limitPerType: Int = DEFAULT_LIMIT_PER_TYPE,
) {
    companion object {
        const val DEFAULT_LIMIT_PER_TYPE = 30
        const val PAGE_STEP = 20
        const val MAX_LIMIT_PER_TYPE = 90
    }
}
