package com.localbuzz.app.domain.usecase.admin

import java.time.Instant

/**
 * Admin-only value types that don't otherwise exist in `domain/model/` —
 * kept here (rather than `domain/model/`, which isn't in this chunk's
 * owned file set) since `moderationQueue`/`adminAuditLogs` have no Kotlin
 * domain model anywhere in the repo yet (`DATA_MODEL.md` declares both
 * collections but no chunk has modeled them client-side before this one).
 * `Report`/`BusinessVerificationRequest`/`UserAccount` already exist in
 * `domain/model/` and are reused directly rather than duplicated here.
 */

/** `ADMIN_OPERATIONS.md`'s admin-dashboard counters — mirrors
 * `AdminDashboardResponse` (`functions/src/contracts/admin/schemas.ts`). */
data class AdminDashboardCounters(
    val pendingVerificationCount: Int,
    val openReportCount: Int,
    val moderationQueueCount: Int,
    val suspendedUserCount: Int,
    val recentlyRemovedContentCount: Int,
    val maintenanceEnabled: Boolean,
    val generatedAt: Instant?,
)

enum class ModerationQueueEntityType(val value: String) {
    EVENT("event"), SPECIAL("special"), BUSINESS("business"), BUZZ_MESSAGE("buzz_message"), USER("user"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class ModerationQueueStatus(val value: String) {
    PENDING("pending"), IN_REVIEW("in_review"), RESOLVED("resolved"), DISMISSED("dismissed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/** `moderationQueue/{itemId}` — server-only write (`allow write: if false;`
 * in `firestore.rules`), moderator/admin read. Populated today only by
 * `moderateBuzzMessage`'s uncertain-confidence path (Buzz-moderation
 * chunk) — this admin chunk reads the collection, it doesn't write to it. */
data class ModerationQueueItem(
    val id: String,
    val entityType: ModerationQueueEntityType,
    val entityId: String,
    val channelId: String?,
    val reason: String,
    val flaggedBy: String,
    val status: ModerationQueueStatus,
    val createdAt: Instant?,
    val updatedAt: Instant?,
)

/** `adminAuditLogs/{logId}` — immutable, admin-read-only, Admin-SDK-write-only. */
data class AdminAuditLogEntry(
    val id: String,
    val actorUid: String,
    val actorRoles: List<String>,
    val actionType: String,
    val entityType: String,
    val entityId: String,
    val beforeSummary: String?,
    val afterSummary: String?,
    val reason: String?,
    val requestId: String?,
    val createdAt: Instant?,
)

/** Mirrors `OperationalMetricsResponse` (`functions/src/contracts/admin/schemas.ts`). */
data class OperationalMetrics(
    val windowDays: Int,
    val newAccounts: Int,
    val publishedEvents: Int,
    val publishedSpecials: Int,
    val activeBusinesses: Int,
    val tripsCreated: Int,
    val buzzMessagesSent: Int,
    val reportsFiled: Int,
    val verificationBacklog: Int,
    val pushDeliveryFailureRate: Double?,
    val functionErrorRate: Double?,
    val generatedAt: Instant?,
)

enum class ReportResolutionAction(val value: String) {
    DISMISS("dismiss"), HIDE("hide"), REMOVE("remove"), RESTORE("restore"), ESCALATE("escalate"),
    SUSPEND_USER("suspend_user"), REACTIVATE_USER("reactivate_user"), ADD_NOTE("add_note"), MARK_DUPLICATE("mark_duplicate");
}

enum class ContentModerationAction(val value: String) { HIDE("hide"), REMOVE("remove"), RESTORE("restore") }

enum class AdminContentEntityType(val value: String) {
    EVENT("event"), SPECIAL("special"), BUSINESS("business"), BUZZ_MESSAGE("buzz_message"),
}

enum class FeaturableEntityType(val value: String) { EVENT("event"), SPECIAL("special"), BUSINESS("business") }

enum class VerificationReviewDecision(val value: String) { APPROVED("approved"), REJECTED("rejected") }
