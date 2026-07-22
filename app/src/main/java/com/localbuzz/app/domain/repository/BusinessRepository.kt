package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SocialLinks

interface BusinessRepository {
    suspend fun getBusiness(businessId: String): DomainResult<Business>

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

    /** Published/active businesses within [radiusMiles] of the given center, nearest first. */
    suspend fun queryActiveBusinessesNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
    ): DomainResult<List<Business>>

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
