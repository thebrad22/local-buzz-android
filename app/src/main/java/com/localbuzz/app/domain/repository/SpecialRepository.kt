package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.Special
import java.time.Instant

interface SpecialRepository {
    suspend fun getSpecial(specialId: String): DomainResult<Special>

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

    /** Published specials within [radiusMiles] of the given center, nearest first. */
    suspend fun queryPublishedSpecialsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
    ): DomainResult<List<Special>>
}
