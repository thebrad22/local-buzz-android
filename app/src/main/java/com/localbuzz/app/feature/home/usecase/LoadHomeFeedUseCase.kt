package com.localbuzz.app.feature.home.usecase

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import com.localbuzz.app.feature.home.model.HomeCategoryChip
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

/** One nearby-query result per collection, each independently
 * success/failure — so one query failing never blanks the other two
 * sections (`APP_SPEC.md`: "avoid one section failure blanking the entire
 * Home screen"). */
data class HomeFeedBundle(
    val events: DomainResult<NearbyQueryPage<Event>>,
    val specials: DomainResult<NearbyQueryPage<Special>>,
    val businesses: DomainResult<NearbyQueryPage<Business>>,
)

/**
 * The "LoadHomeFeed"/"RefreshHomeFeed" use case (`APP_SPEC.md`) — one
 * concurrent, one-shot, bounded fetch per collection (never a real-time
 * listener on any of the three; see `HOME_FEED.md`'s performance section).
 * The same call serves both the initial load and pull-to-refresh; the
 * ViewModel decides how to present `isInitialLoading` vs. `isRefreshing`.
 */
class LoadHomeFeedUseCase @Inject constructor(
    private val eventRepository: EventRepository,
    private val specialRepository: SpecialRepository,
    private val businessRepository: BusinessRepository,
) {
    suspend operator fun invoke(
        center: GeoLocation,
        radiusMiles: Double,
        categoryChip: HomeCategoryChip,
        limit: Int,
    ): HomeFeedBundle = coroutineScope {
        val eventsDeferred = async {
            eventRepository.queryPublishedEventsNear(
                centerLatitude = center.latitude,
                centerLongitude = center.longitude,
                radiusMiles = radiusMiles,
                category = categoryChip.eventCategory,
                limit = limit,
            )
        }
        val specialsDeferred = async {
            specialRepository.queryPublishedSpecialsNear(
                centerLatitude = center.latitude,
                centerLongitude = center.longitude,
                radiusMiles = radiusMiles,
                limit = limit,
            )
        }
        val businessesDeferred = async {
            businessRepository.queryActiveBusinessesNear(
                centerLatitude = center.latitude,
                centerLongitude = center.longitude,
                radiusMiles = radiusMiles,
                category = categoryChip.businessCategoryFilter,
                limit = limit,
            )
        }
        HomeFeedBundle(eventsDeferred.await(), specialsDeferred.await(), businessesDeferred.await())
    }
}
