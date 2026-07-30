package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryDefaults
import com.localbuzz.app.domain.model.NearbyQueryPage
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface EventRepository {
    suspend fun getEvent(eventId: String): DomainResult<Event>

    /** Real-time single-document observation — used by the Event detail
     * screen so a status change (e.g. an owner cancelling the event while
     * it's open) is reflected live, unlike [getEvent]'s one-shot fetch.
     * [CachedValue.isFromCache] drives the "Showing saved information"
     * offline label. */
    fun observeEvent(eventId: String): Flow<DomainResult<CachedValue<Event>>>

    /**
     * Up to [limit] other published, upcoming events in the same [category]
     * within [radiusMiles] of [centerLatitude]/[centerLongitude], nearest
     * first, excluding [eventId] itself. Used by Event detail's "Similar
     * Events" section — a best-effort discovery aid, never Gemini-ranked.
     */
    suspend fun getSimilarEvents(
        eventId: String,
        category: EventCategory,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int = 5,
    ): DomainResult<List<NearbyMatch<Event>>>

    /** Published events owned by [businessId], soonest-starting first —
     * Business detail's "Active Events" tab and Event detail's "View
     * Business" content list both use this. */
    suspend fun getPublishedEventsForBusiness(businessId: String, limit: Int = 10): DomainResult<List<Event>>

    suspend fun createEvent(
        ownerUid: String,
        businessId: String?,
        organizerName: String?,
        title: String,
        normalizedTitle: String,
        description: String?,
        category: EventCategory,
        imageUrl: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
        startAt: Instant,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        familyFriendly: Boolean?,
        ageRestriction: String?,
        capacity: Int?,
    ): DomainResult<String>

    /** Auto-publishes a Gemini-discovered event straight to `status = 'published'`
     * (see `eventDiscoveryCreateMap`'s doc comment) so it shows up in
     * Home/Explore without a claim step. Requires [geo] -- an event with no
     * coordinates can't be placed in the geohash-indexed feed query. */
    suspend fun createDiscoveredEvent(
        ownerUid: String,
        title: String,
        normalizedTitle: String,
        description: String?,
        category: EventCategory,
        organizerName: String?,
        venueName: String?,
        geo: GeoLocation,
        geohash: String,
        city: String?,
        state: String?,
        country: String?,
        startAt: Instant,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        sourceUrl: String,
        sourceName: String,
        confidence: Double,
    ): DomainResult<String>

    suspend fun publishEvent(eventId: String): DomainResult<Unit>
    suspend fun cancelEvent(eventId: String): DomainResult<Unit>

    /**
     * Published events within [radiusMiles] of the given center, nearest
     * first, each paired with its exact distance. [category] is an optional
     * server-side equality filter (Home's category chips); [limit] bounds
     * the per-geohash-cell fetch — see `GeoQueryExecutor`'s pagination-
     * strategy doc comment and `HOME_FEED.md`. Never fetches an entire
     * collection.
     */
    suspend fun queryPublishedEventsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: EventCategory? = null,
        limit: Int = NearbyQueryDefaults.DEFAULT_LIMIT,
    ): DomainResult<NearbyQueryPage<Event>>
}
