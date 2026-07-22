package com.localbuzz.app.domain.model

import java.time.Instant

enum class BusinessVerificationStatus(val value: String) {
    UNVERIFIED("unverified"), PENDING("pending"), VERIFIED("verified"),
    REJECTED("rejected"), SUSPENDED("suspended"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class BusinessVerificationMethod(val value: String) {
    DOMAIN_EMAIL("domain_email"), PHONE("phone"), DOCUMENT("document"), MANUAL("manual"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class BusinessStatus(val value: String) {
    DRAFT("draft"), ACTIVE("active"), INACTIVE("inactive"), SUSPENDED("suspended"), DELETED("deleted"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/** Only these keys are ever accepted — matches `firestore.rules`' `hasOnlyAllowedFields` check for this nested object. */
data class SocialLinks(
    val facebook: String? = null,
    val instagram: String? = null,
    val x: String? = null,
    val tiktok: String? = null,
    val youtube: String? = null,
    val linkedin: String? = null,
)

data class OpeningInterval(val opensAt: String, val closesAt: String)

data class DayHours(val closed: Boolean = true, val intervals: List<OpeningInterval> = emptyList())

data class SpecialHoursOverride(val date: String, val closed: Boolean, val intervals: List<OpeningInterval> = emptyList())

/** `weekly` keys are lowercase weekday names: monday..sunday. */
data class BusinessHours(
    val timezone: String,
    val weekly: Map<String, DayHours>,
    val specialHours: List<SpecialHoursOverride> = emptyList(),
) {
    companion object {
        val WEEKDAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
    }
}

/**
 * `businesses/{businessId}`. [verificationStatus], [verificationMethod], and
 * [status]-as-`suspended` are server/admin-only writes — an owner can never
 * self-verify or un-suspend (SECURITY.md). [managerUids] changes go through
 * a trusted backend workflow, not a direct client array update.
 */
data class Business(
    val id: String,
    val schemaVersion: Int,
    val ownerUid: String,
    val managerUids: List<String>,
    val name: String,
    val normalizedName: String,
    val slug: String,
    val category: String,
    val description: String?,
    val email: String?,
    val phone: String?,
    val websiteUrl: String?,
    val socialLinks: SocialLinks,
    val address: Address?,
    val geo: GeoLocation?,
    val geohash: String?,
    val city: String?,
    val state: String?,
    val country: String?,
    val timezone: String?,
    val hours: BusinessHours?,
    val logoUrl: String?,
    val coverImageUrl: String?,
    val verificationStatus: BusinessVerificationStatus,
    val verificationMethod: BusinessVerificationMethod?,
    val status: BusinessStatus,
    val profileCompleteness: Int,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val publishedAt: Instant?,
) {
    companion object {
        const val MAX_NAME_LENGTH = 120
        const val MAX_DESCRIPTION_LENGTH = 2000
    }
}

enum class BusinessVerificationRequestMethod(val value: String) {
    DOMAIN_EMAIL("domain_email"), PHONE("phone"), DOCUMENT("document"), MANUAL("manual"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class BusinessVerificationRequestStatus(val value: String) {
    PENDING("pending"), APPROVED("approved"), REJECTED("rejected"), CANCELLED("cancelled"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * `businessVerificationRequests/{requestId}`. [reviewerUid]/[reviewReason]/
 * [status] transitions to approved/rejected are server/admin-only — the
 * requester can read but never approve their own request (SECURITY.md).
 */
data class BusinessVerificationRequest(
    val id: String,
    val schemaVersion: Int,
    val businessId: String,
    val requesterUid: String,
    val method: BusinessVerificationRequestMethod,
    val businessEmail: String?,
    val businessPhone: String?,
    val evidenceStoragePath: String?,
    val notes: String?,
    val status: BusinessVerificationRequestStatus,
    val reviewerUid: String?,
    val reviewReason: String?,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val reviewedAt: Instant?,
) {
    companion object {
        const val MAX_NOTES_LENGTH = 1000
    }
}
