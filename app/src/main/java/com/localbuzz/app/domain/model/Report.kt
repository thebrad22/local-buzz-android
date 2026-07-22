package com.localbuzz.app.domain.model

import java.time.Instant

enum class ReportEntityType(val value: String) {
    EVENT("event"), SPECIAL("special"), BUSINESS("business"), BUZZ_MESSAGE("buzz_message"), USER("user"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/** First-pass working set — moderator/admin tooling in a later chunk may extend this list. */
enum class ReportStatus(val value: String) {
    PENDING("pending"), IN_REVIEW("in_review"), RESOLVED("resolved"), DISMISSED("dismissed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * `reports/{reportId}`. [assignedModeratorUid]/[resolution]/[status]
 * transitions beyond the initial "pending" are moderator/admin-only — the
 * reporter can create and (optionally) read their own report, never
 * triage it (SECURITY.md). Not publicly listable.
 */
data class Report(
    val id: String,
    val schemaVersion: Int,
    val reporterUid: String,
    val entityType: ReportEntityType,
    val entityId: String,
    val reason: String,
    val details: String?,
    val status: ReportStatus,
    val assignedModeratorUid: String?,
    val resolution: String?,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val resolvedAt: Instant?,
) {
    companion object {
        const val MAX_REASON_LENGTH = 200
        const val MAX_DETAILS_LENGTH = 2000
    }
}
