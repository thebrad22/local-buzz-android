package com.localbuzz.app.domain.model

import java.time.Instant
import java.time.LocalDate

enum class TripStatus(val value: String) {
    ACTIVE("active"), COMPLETED("completed"), ARCHIVED("archived"), DELETED("deleted"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class TripPace(val value: String) {
    RELAXED("relaxed"), BALANCED("balanced"), PACKED("packed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

enum class TransportMode(val value: String) {
    WALKING("walking"), DRIVING("driving"), TRANSIT("transit"), MIXED("mixed"), UNKNOWN("unknown");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN }
}

/** `trips/{tripId}` — owner-only. [startDate]/[endDate] are date-only (no time-of-day), per `DATA_MODEL.md`'s timestamp conventions. */
data class Trip(
    val id: String,
    val schemaVersion: Int,
    val ownerUid: String,
    val name: String,
    val destinationLabel: String?,
    val destinationGeo: GeoLocation?,
    val destinationGeohash: String?,
    val destinationCity: String?,
    val destinationState: String?,
    val destinationCountry: String?,
    val timezone: String?,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val interests: List<String>,
    val travelerType: String?,
    val budget: String?,
    val pace: TripPace,
    val transportMode: TransportMode,
    val status: TripStatus,
    val createdAt: Instant?,
    val updatedAt: Instant?,
) {
    companion object {
        const val MAX_NAME_LENGTH = 100
        const val MAX_INTERESTS = 20
    }
}
