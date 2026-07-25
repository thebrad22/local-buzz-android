package com.localbuzz.app.domain.model

/**
 * Response shape of the `moderateBuzzMessage` callable (BUZZ.md §4) —
 * mirrors `functions/src/contracts/moderation/moderationContracts.ts`'s
 * `ModerateBuzzMessageResponse` by hand (no shared codegen between the two
 * languages in this project). [rejectionReason] is only non-null when
 * [status] is [ModerationStatus.HIDDEN] or [ModerationStatus.REMOVED] — a
 * short, user-facing string, never a raw provider label.
 */
data class BuzzModerationCheckResult(
    val status: ModerationStatus,
    val labels: List<String>,
    val rejectionReason: String?,
)
