package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class SocialLinksDto @JvmOverloads constructor(
    var facebook: String? = null,
    var instagram: String? = null,
    var x: String? = null,
    var tiktok: String? = null,
    var youtube: String? = null,
    var linkedin: String? = null,
)

data class OpeningIntervalDto @JvmOverloads constructor(
    var opensAt: String = "",
    var closesAt: String = "",
)

data class DayHoursDto @JvmOverloads constructor(
    var closed: Boolean = true,
    var intervals: List<OpeningIntervalDto> = emptyList(),
)

data class SpecialHoursOverrideDto @JvmOverloads constructor(
    var date: String = "",
    var closed: Boolean = true,
    var intervals: List<OpeningIntervalDto> = emptyList(),
)

data class BusinessHoursDto @JvmOverloads constructor(
    var timezone: String = "",
    var weekly: Map<String, DayHoursDto> = emptyMap(),
    var specialHours: List<SpecialHoursOverrideDto> = emptyList(),
)

data class BusinessDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var ownerUid: String = "",
    var managerUids: List<String> = emptyList(),
    var sourceType: String = "user_registered",
    var name: String = "",
    var normalizedName: String = "",
    var slug: String = "",
    var category: String = "",
    var description: String? = null,
    var email: String? = null,
    var phone: String? = null,
    var websiteUrl: String? = null,
    var socialLinks: SocialLinksDto = SocialLinksDto(),
    var address: AddressDto? = null,
    var geo: GeoPoint? = null,
    var geohash: String? = null,
    var city: String? = null,
    var state: String? = null,
    var country: String? = null,
    var timezone: String? = null,
    var hours: BusinessHoursDto? = null,
    var logoUrl: String? = null,
    var coverImageUrl: String? = null,
    var verificationStatus: String = "unverified",
    var verificationMethod: String? = null,
    var status: String = "draft",
    var profileCompleteness: Long = 0,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var publishedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
