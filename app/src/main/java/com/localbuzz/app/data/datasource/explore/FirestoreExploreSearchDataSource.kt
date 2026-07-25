package com.localbuzz.app.data.datasource.explore

import com.localbuzz.app.core.search.ExploreSearchDataSource
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import javax.inject.Inject

/**
 * Composes the existing geohash-bounded, status-filtered nearby-query
 * methods on [EventRepository]/[SpecialRepository]/[BusinessRepository]
 * rather than re-implementing `GeoQueryExecutor` calls directly against
 * Firestore collections a second time -- that logic is already correct and
 * already covered by Chunk 3/5's rules and repository tests; duplicating it
 * here would only create a second place for the same bug to be fixed twice.
 * See [ExploreSearchDataSource]'s doc comment for the swappable-backend
 * rationale.
 */
class FirestoreExploreSearchDataSource @Inject constructor(
    private val eventRepository: EventRepository,
    private val specialRepository: SpecialRepository,
    private val businessRepository: BusinessRepository,
) : ExploreSearchDataSource {

    override suspend fun searchEvents(
        center: GeoLocation,
        radiusMiles: Double,
        category: EventCategory?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Event>> = eventRepository.queryPublishedEventsNear(
        centerLatitude = center.latitude,
        centerLongitude = center.longitude,
        radiusMiles = radiusMiles,
        category = category,
        limit = limit,
    )

    override suspend fun searchSpecials(
        center: GeoLocation,
        radiusMiles: Double,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Special>> = specialRepository.queryPublishedSpecialsNear(
        centerLatitude = center.latitude,
        centerLongitude = center.longitude,
        radiusMiles = radiusMiles,
        limit = limit,
    )

    override suspend fun searchBusinesses(
        center: GeoLocation,
        radiusMiles: Double,
        category: String?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Business>> = businessRepository.queryActiveBusinessesNear(
        centerLatitude = center.latitude,
        centerLongitude = center.longitude,
        radiusMiles = radiusMiles,
        category = category,
        limit = limit,
    )
}
