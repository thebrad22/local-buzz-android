package com.localbuzz.app.domain.model

import java.time.Instant

enum class SavedItemEntityType(val value: String) {
    EVENT("event"), SPECIAL("special"), BUSINESS("business"), UNKNOWN("unknown");
    companion object {
        val ALLOWED_VALUES = setOf(EVENT.value, SPECIAL.value, BUSINESS.value)
        fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

/**
 * `users/{uid}/savedItems/{savedItemId}` — owner-only. [id] follows the
 * deterministic `{entityType}_{entityId}` scheme (see
 * `FirestorePaths.savedItemId`) so re-saving the same item is idempotent
 * instead of creating a duplicate.
 */
data class SavedItem(
    val id: String,
    val uid: String,
    val schemaVersion: Int,
    val entityType: SavedItemEntityType,
    val entityId: String,
    val createdAt: Instant?,
)
