package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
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

    /**
     * Claims an [com.localbuzz.app.domain.model.BusinessStatus.UNCLAIMED]
     * business discovered by `discoverExternalBusinesses`
     * (`BUSINESS_DISCOVERY.md`) — a Firestore transaction that verifies the
     * doc is still unclaimed (`status == unclaimed`, `ownerUid == ""`
     * sentinel) before setting `ownerUid = claimingUid` and `status =
     * draft`, matching `firestore.rules`' narrow claim-transition allowlist
     * exactly. `sourceType` is left untouched — claiming transfers
     * ownership, not provenance. Fails with [com.localbuzz.app.domain.error.DomainError]
     * if the business no longer exists or was already claimed by someone
     * else (a benign, expected race — two users can discover and try to
     * claim the same unclaimed listing).
     */
    suspend fun claimBusiness(businessId: String, claimingUid: String): DomainResult<Unit>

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
