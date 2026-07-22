package com.localbuzz.app.domain.model

import java.time.Instant

enum class ModerationStatus(val value: String) {
    PENDING("pending"), APPROVED("approved"), REJECTED("rejected"),
    HIDDEN("hidden"), REMOVED("removed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/**
 * `buzzChannels/{channelId}/messages/{messageId}`. [moderationStatus]/
 * [moderationLabels] are never client-writable (SECURITY.md) — an author can
 * create as themselves, edit their own [text] within a configured time
 * window, and soft-delete (set [deletedAt]), nothing else.
 */
data class BuzzMessage(
    val id: String,
    val channelId: String,
    val schemaVersion: Int,
    val authorUid: String,
    val text: String?,
    val imageUrl: String?,
    val replyToMessageId: String?,
    val reactionCounts: Map<String, Int>,
    val moderationStatus: ModerationStatus,
    val moderationLabels: List<String>,
    val createdAt: Instant?,
    val editedAt: Instant?,
    val deletedAt: Instant?,
) {
    companion object {
        const val MAX_TEXT_LENGTH = 1000
        const val EDIT_WINDOW_MINUTES = 15L
    }
}
