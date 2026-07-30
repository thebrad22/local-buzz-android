package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyQueryDefaults
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.Special
import kotlinx.coroutines.flow.Flow

interface BusinessRepository {
    suspend fun getBusiness(businessId: String): DomainResult<Business>

    /** Real-time observation for the Business detail screen. */
    fun observeBusiness(businessId: String): Flow<DomainResult<CachedValue<Business>>>

    /** Published, not-yet-ended events owned by this business, soonest
     * first — thin wrapper over [com.localbuzz.app.domain.repository.EventRepository.getPublishedEventsForBusiness]
     * plus an in-memory "hasn't ended" filter, since "active" for an event
     * means published and still relevant, not just published. */
    suspend fun getActiveEventsForBusiness(businessId: String, limit: Int = 10): DomainResult<List<Event>>

    /** Published, not-yet-expired specials owned by this business, soonest-
     * expiring first. */
    suspend fun getActiveSpecialsForBusiness(businessId: String, limit: Int = 10): DomainResult<List<Special>>

    suspend fun createBusiness(
        ownerUid: String,
        name: String,
        normalizedName: String,
        slug: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: SocialLinks,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<String>

    /** Auto-publishes a Gemini-discovered business straight to `status = 'active'`
     * (see `businessDiscoveryCreateMap`'s doc comment) so it shows up in
     * Home/Explore without a claim step. Requires [geo] -- a business with no
     * coordinates can't be placed in the geohash-indexed feed query. */
    suspend fun createDiscoveredBusiness(
        ownerUid: String,
        name: String,
        normalizedName: String,
        slug: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        geo: GeoLocation,
        geohash: String,
        city: String?,
        state: String?,
        country: String?,
        sourceUrl: String,
        sourceName: String,
        confidence: Double,
        hours: BusinessHours? = null,
    ): DomainResult<String>

    suspend fun updateBusinessProfile(
        businessId: String,
        name: String? = null,
        description: String? = null,
        email: String? = null,
        phone: String? = null,
        websiteUrl: String? = null,
        socialLinks: SocialLinks? = null,
        address: Address? = null,
        logoUrl: String? = null,
        coverImageUrl: String? = null,
    ): DomainResult<Unit>

    /**
     * Active businesses within [radiusMiles] of the given center, nearest
     * first, each paired with its exact distance. [category] is an optional
     * server-side equality filter on the business's free-form `category`
     * string (best-effort — see `HOME_FEED.md`'s known limitations, since
     * business categories aren't a closed enum yet). "New on LocalBuzz"
     * (`createdAt` recency) filtering happens in memory over the fetched
     * batch, for the same reason date filtering can't compose with the
     * geohash range server-side.
     */
    suspend fun queryActiveBusinessesNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: String? = null,
        limit: Int = NearbyQueryDefaults.DEFAULT_LIMIT,
    ): DomainResult<NearbyQueryPage<Business>>

    suspend fun submitVerificationRequest(
        businessId: String,
        requesterUid: String,
        method: BusinessVerificationRequestMethod,
        businessEmail: String?,
        businessPhone: String?,
        evidenceStoragePath: String?,
        notes: String?,
    ): DomainResult<String>
}
