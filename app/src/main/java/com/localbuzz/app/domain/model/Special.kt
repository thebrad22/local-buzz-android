package com.localbuzz.app.domain.model

import java.time.Instant

enum class SpecialStatus(val value: String) {
    DRAFT("draft"), PUBLISHED("published"), EXPIRED("expired"),
    UNPUBLISHED("unpublished"), REMOVED("removed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * `specials/{specialId}`. [sponsored] and [popularityScore] are always
 * server-controlled — never taken from client input (SECURITY.md).
 */
data class Special(
    val id: String,
    val schemaVersion: Int,
    val ownerUid: String,
    val businessId: String,
    val title: String,
    val normalizedTitle: String,
    val description: String?,
    val imageUrl: String?,
    val originalPrice: Double?,
    val offerPrice: Double?,
    val currency: String?,
    val couponCode: String?,
    val terms: String?,
    val startsAt: Instant,
    val expiresAt: Instant,
    val redemptionUrl: String?,
    val redemptionInstructions: String?,
    val inStore: Boolean,
    val online: Boolean,
    val quantityCap: Int?,
    val address: Address?,
    val geo: GeoLocation?,
    val geohash: String?,
    val city: String?,
    val state: String?,
    val country: String?,
    val timezone: String?,
    val status: SpecialStatus,
    val sponsored: Boolean,
    val popularityScore: Double,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val publishedAt: Instant?,
) {
    companion object {
        const val MAX_TITLE_LENGTH = 150
        const val MAX_DESCRIPTION_LENGTH = 3000
        const val MAX_COUPON_CODE_LENGTH = 40
        val APPROVED_URL_SCHEMES = setOf("http", "https")
    }
}
