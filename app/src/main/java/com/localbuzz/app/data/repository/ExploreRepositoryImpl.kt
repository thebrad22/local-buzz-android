package com.localbuzz.app.data.repository

import com.localbuzz.app.core.search.ExploreSearchDataSource
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.usecase.explore.ExploreRepository
import com.localbuzz.app.domain.usecase.explore.ExploreSearchBundle
import com.localbuzz.app.domain.usecase.explore.ExploreSearchQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

/**
 * Only queries the collections [ExploreSearchQuery.filters]'s `resultTypes`
 * actually asks for, concurrently -- mirrors `LoadHomeFeedUseCase`'s
 * established one-concurrent-fetch-per-collection pattern (`HOME_FEED.md` §2).
 */
class ExploreRepositoryImpl @Inject constructor(
    private val searchDataSource: ExploreSearchDataSource,
) : ExploreRepository {

    override suspend fun search(query: ExploreSearchQuery): ExploreSearchBundle = coroutineScope {
        val filters = query.filters
        val categoryId = filters.category

        val eventsDeferred = if (filters.eventsIncluded) {
            async {
                searchDataSource.searchEvents(
                    center = query.center,
                    radiusMiles = filters.radiusMiles.toDouble(),
                    category = categoryId?.let { id -> EventCategory.entries.firstOrNull { it.value == id } },
                    limit = query.limitPerType,
                )
            }
        } else {
            null
        }
        val specialsDeferred = if (filters.specialsIncluded) {
            async {
                searchDataSource.searchSpecials(
                    center = query.center,
                    radiusMiles = filters.radiusMiles.toDouble(),
                    limit = query.limitPerType,
                )
            }
        } else {
            null
        }
        val businessesDeferred = if (filters.businessesIncluded) {
            async {
                searchDataSource.searchBusinesses(
                    center = query.center,
                    radiusMiles = filters.radiusMiles.toDouble(),
                    category = categoryId,
                    limit = query.limitPerType,
                )
            }
        } else {
            null
        }

        ExploreSearchBundle(
            events = eventsDeferred?.await(),
            specials = specialsDeferred?.await(),
            businesses = businessesDeferred?.await(),
        )
    }
}
