package com.localbuzz.app.core.search

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special

/**
 * The swappable search backend behind [com.localbuzz.app.domain.usecase.explore.ExploreRepository].
 * Firestore is not a true full-text search engine, so the shape of this
 * interface is deliberately backend-agnostic: it only asks for a geo-bounded
 * page per collection, never a Firestore-specific query object. Today's only
 * implementation ([com.localbuzz.app.data.datasource.explore.FirestoreExploreSearchDataSource])
 * composes the existing geohash-bounded `EventRepository`/`SpecialRepository`/
 * `BusinessRepository` queries; a future Algolia/Typesense/Meilisearch-backed
 * implementation could satisfy this exact same interface with zero change to
 * `ExploreRepositoryImpl`, the filtering/ranking use cases, or any UI code.
 * No such external provider is configured by this chunk -- see `EXPLORE.md`.
 *
 * This interface intentionally does **not** accept the free-text query
 * itself -- text/prefix matching happens in-memory over the returned batch
 * (`QueryNormalizer`/`ExploreResultFilter`), the same architecture
 * `HOME_FEED.md` §2/§9 already uses for date-window filtering, since neither
 * Firestore's existing indexes nor this chunk's file-ownership boundary
 * allow adding a second composite index that combines a `normalizedTitle`/
 * `normalizedName` range filter with the geohash range filter.
 */
interface ExploreSearchDataSource {
    suspend fun searchEvents(
        center: GeoLocation,
        radiusMiles: Double,
        category: EventCategory?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Event>>

    suspend fun searchSpecials(
        center: GeoLocation,
        radiusMiles: Double,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Special>>

    suspend fun searchBusinesses(
        center: GeoLocation,
        radiusMiles: Double,
        category: String?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Business>>
}
