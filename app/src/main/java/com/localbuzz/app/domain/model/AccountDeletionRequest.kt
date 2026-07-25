package com.localbuzz.app.domain.model

import java.time.Instant

/** `accountDeletionRequests/{requestId}` — owner create/read, server processing (DATA_MODEL.md, APP_SPEC.md §4.6). */
enum class AccountDeletionStatus(val value: String) {
    REQUESTED("requested"),
    SCHEDULED("scheduled"),
    PROCESSING("processing"),
    BLOCKED("blocked"),
    COMPLETED("completed"),
    FAILED("failed"),
    CANCELLED("cancelled"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun fromValue(value: String?): AccountDeletionStatus = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

/** How the user chose to handle each business they own, submitted at request time. */
enum class BusinessDispositionChoice(val value: String) {
    TRANSFER("transfer"),
    DEACTIVATE("deactivate"),
    REQUEST_SUPPORT_REVIEW("request_support_review"),
    ;

    companion object {
        fun fromValue(value: String?): BusinessDispositionChoice? = entries.firstOrNull { it.value == value }
    }
}

data class BusinessDisposition(
    val businessId: String,
    val choice: BusinessDispositionChoice,
    /** Only meaningful when [choice] is [BusinessDispositionChoice.TRANSFER]. */
    val transferToUid: String? = null,
)

/**
 * A user's request to permanently delete their account. [status] transitions
 * ([AccountDeletionStatus.BLOCKED] when a business disposition is still
 * unresolved, [COMPLETED]/[FAILED] after backend processing) are server-only
 * — never client-writable (SECURITY.md). [businessDispositions] and
 * [acknowledgedSubscriptionWarning] are the only fields the client sets, at
 * create time.
 */
data class AccountDeletionRequest(
    val id: String,
    val uid: String,
    val schemaVersion: Int,
    val status: AccountDeletionStatus,
    val businessDispositions: List<BusinessDisposition>,
    val acknowledgedSubscriptionWarning: Boolean,
    val failureReason: String?,
    val requestedAt: Instant?,
    val processedAt: Instant?,
)
