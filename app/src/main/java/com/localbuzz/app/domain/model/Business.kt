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
    DRAFT("draft"), ACTIVE("active"), INACTIVE("inactive"), SUSPENDED("suspended"), DELETED("deleted"),
    /** Written only by the `discoverExternalBusinesses` pipeline (Admin SDK) — a real business found via
     * web search that hasn't registered with the app yet. Publicly readable (same as `ACTIVE`) so it can
     * surface in Home/Explore with an "Unclaimed" badge; transitions to `DRAFT` the moment its rightful
     * owner claims it (`BusinessRepository.claimBusiness`, `firestore.rules`'s claim-transition branch) —
     * never client-creatable directly (`BUSINESS_DISCOVERY.md`). */
    UNCLAIMED("unclaimed"),
    UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * Provenance of a `businesses/{businessId}` document. [EXTERNAL_DISCOVERED]
 * is written only by the `discoverExternalBusinesses` pipeline and always
 * starts life as [BusinessStatus.UNCLAIMED] with [Business.ownerUid] set to
 * the empty-string sentinel (`""`) — see [Business.ownerUid]'s own doc
 * comment. Claiming a business (`BusinessRepository.claimBusiness`)
 * transfers ownership but deliberately leaves `sourceType` as
 * [EXTERNAL_DISCOVERED] — it preserves *how the listing was created*, not
 * who currently owns it.
 */
enum class BusinessSourceType(val value: String) {
    USER_REGISTERED("user_registered"), EXTERNAL_DISCOVERED("external_discovered"), UNKNOWN("unknown");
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
    /** `""` is the sentinel for "no owner yet" — used only by
     * [BusinessSourceType.EXTERNAL_DISCOVERED] businesses in
     * [BusinessStatus.UNCLAIMED] state. Kept non-nullable (rather than
     * `String?`) so every existing `ownerUid ==`/`in`-comparison across the
     * codebase keeps working unchanged; only the claim flow
     * (`BusinessRepository.claimBusiness`) ever writes a real uid over this
     * sentinel. */
    val ownerUid: String,
    val managerUids: List<String>,
    val sourceType: BusinessSourceType,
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
