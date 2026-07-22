package com.localbuzz.app.domain.model

import java.time.Instant
import java.time.LocalDate

enum class TripItemType(val value: String) {
    LOCAL_EVENT("local_event"), EXTERNAL_EVENT("external_event"), CUSTOM("custom"),
    MEAL("meal"), TRAVEL("travel"), LODGING("lodging"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/** Deliberately narrow — only fields safe to copy from an external/Gemini-discovered event (APP_SPEC.md §6.5). */
data class ExternalEventSnapshot(
    val title: String,
    val description: String?,
    val imageUrl: String?,
    val sourceUrl: String?,
    val sourceName: String?,
)

/**
 * `trips/{tripId}/items/{itemId}` — trip-owner-only. [verificationStatus]
 * can never be client-set to a "verified" value for an
 * [TripItemType.EXTERNAL_EVENT] item (SECURITY.md) — that's server-only.
 */
data class TripItem(
    val id: String,
    val tripId: String,
    val schemaVersion: Int,
    val type: TripItemType,
    val eventId: String?,
    val externalEventSnapshot: ExternalEventSnapshot?,
    val title: String,
    val date: LocalDate?,
    val startTime: String?,
    val endTime: String?,
    val timezone: String?,
    val venueName: String?,
    val address: Address?,
    val geo: GeoLocation?,
    val costLabel: String?,
    val sourceType: SourceType,
    val sourceUrl: String?,
    val sourceName: String?,
    val verificationStatus: EventVerificationStatus,
    val notes: String?,
    val sortOrder: Int,
    val isFixed: Boolean,
    val createdAt: Instant?,
    val updatedAt: Instant?,
) {
    companion object {
        const val MAX_TITLE_LENGTH = 150
        const val MAX_NOTES_LENGTH = 1000
        const val MIN_SORT_ORDER = 0
        const val MAX_SORT_ORDER = 10_000
        val APPROVED_URL_SCHEMES = setOf("http", "https")
    }
}
