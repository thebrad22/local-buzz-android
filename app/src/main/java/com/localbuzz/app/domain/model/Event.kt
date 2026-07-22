package com.localbuzz.app.domain.model

import java.time.Instant

enum class EventCategory(val value: String) {
    FOOD("food"), LIVE_MUSIC("live_music"), NIGHTLIFE("nightlife"), SPORTS("sports"),
    FAMILY("family"), OUTDOORS("outdoors"), ARTS_CULTURE("arts_culture"), SHOPPING("shopping"),
    COMMUNITY("community"), FESTIVAL("festival"), WELLNESS("wellness"), TRAVEL("travel"),
    OTHER("other"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class CostType(val value: String) {
    FREE("free"), FIXED("fixed"), RANGE("range"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

data class Cost(
    val type: CostType,
    val minAmount: Double? = null,
    val maxAmount: Double? = null,
    val currency: String? = null,
    val displayLabel: String? = null,
)

enum class SourceType(val value: String) {
    BUSINESS("business"), ADMIN("admin"), EXTERNAL("external"), USER_SUBMITTED("user_submitted"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class EventVerificationStatus(val value: String) {
    BUSINESS_VERIFIED("business_verified"), ADMIN_VERIFIED("admin_verified"), SOURCE_BACKED("source_backed"),
    UNVERIFIED("unverified"), REJECTED("rejected"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class EventStatus(val value: String) {
    DRAFT("draft"), PUBLISHED("published"), CANCELLED("cancelled"),
    EXPIRED("expired"), UNPUBLISHED("unpublished"), REMOVED("removed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * `events/{eventId}`. [sourceType]/[sourceUrl]/[sourceName]/[sourceRetrievedAt]/
 * [sourceConfidence] are server-controlled for externally-sourced events — an
 * owner can never edit them or mark an external event as verified.
 * [sponsored] and [popularityScore] are always server-controlled
 * (SECURITY.md).
 */
data class Event(
    val id: String,
    val schemaVersion: Int,
    val ownerUid: String?,
    val businessId: String?,
    val organizerName: String?,
    val title: String,
    val normalizedTitle: String,
    val description: String?,
    val category: EventCategory,
    val imageUrl: String?,
    val venueName: String?,
    val address: Address?,
    val geo: GeoLocation?,
    val geohash: String?,
    val city: String?,
    val state: String?,
    val country: String?,
    val timezone: String?,
    val startAt: Instant,
    val endAt: Instant?,
    val recurrence: String?,
    val cost: Cost?,
    val ticketUrl: String?,
    val familyFriendly: Boolean?,
    val ageRestriction: String?,
    val capacity: Int?,
    val sourceType: SourceType,
    val sourceUrl: String?,
    val sourceName: String?,
    val sourceRetrievedAt: Instant?,
    val sourceConfidence: Double?,
    val verificationStatus: EventVerificationStatus,
    val status: EventStatus,
    val sponsored: Boolean,
    val popularityScore: Double,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val publishedAt: Instant?,
    val cancelledAt: Instant?,
) {
    companion object {
        const val MAX_TITLE_LENGTH = 150
        const val MAX_DESCRIPTION_LENGTH = 5000
        val APPROVED_URL_SCHEMES = setOf("http", "https")
    }
}
