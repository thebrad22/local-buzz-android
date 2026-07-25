package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryDefaults
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface SpecialRepository {
    suspend fun getSpecial(specialId: String): DomainResult<Special>

    /** Real-time observation for the Special detail screen (a coupon
     * getting removed/expired while the screen is open should update live). */
    fun observeSpecial(specialId: String): Flow<DomainResult<CachedValue<Special>>>

    /** Up to [limit] other published, currently-active specials within
     * [radiusMiles], nearest first, excluding [specialId]. Specials have no
     * category field (`HOME_FEED.md`'s known limitation), so "similar" here
     * means area + active window only, not a category match. */
    suspend fun getSimilarSpecials(
        specialId: String,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int = 5,
    ): DomainResult<List<NearbyMatch<Special>>>

    /** Published specials owned by [businessId], soonest-expiring first. */
    suspend fun getPublishedSpecialsForBusiness(businessId: String, limit: Int = 10): DomainResult<List<Special>>

    suspend fun createSpecial(
        ownerUid: String,
        businessId: String,
        title: String,
        normalizedTitle: String,
        description: String?,
        imageUrl: String?,
        originalPrice: Double?,
        offerPrice: Double?,
        currency: String?,
        couponCode: String?,
        terms: String?,
        startsAt: Instant,
        expiresAt: Instant,
        redemptionUrl: String?,
        redemptionInstructions: String?,
        inStore: Boolean,
        online: Boolean,
        quantityCap: Int?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<String>

    suspend fun publishSpecial(specialId: String): DomainResult<Unit>

    /**
     * Published, currently-active specials (`expiresAt > now` is applied by
     * the caller, since Firestore can't combine a second range filter with
     * the geohash range — see `HOME_FEED.md`) within [radiusMiles] of the
     * given center, nearest first, each paired with its exact distance.
     */
    suspend fun queryPublishedSpecialsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int = NearbyQueryDefaults.DEFAULT_LIMIT,
    ): DomainResult<NearbyQueryPage<Special>>
}
