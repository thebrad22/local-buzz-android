package com.localbuzz.app.domain.model

import com.localbuzz.app.core.location.GeoDistance

/**
 * Firebase-agnostic coordinate pair — the domain layer never sees a
 * Firestore `GeoPoint` directly (mappers convert at the data-layer
 * boundary). Every geo-tagged entity stores this alongside a sibling
 * `geohash` string field (not nested inside this type), matching
 * `DATA_MODEL.md`'s "GeoPoint is the source of truth, geohash is a
 * radius-query optimization" convention.
 */
data class GeoLocation(val latitude: Double, val longitude: Double) {
    init {
        require(GeoDistance.isValidLatitude(latitude)) { "Invalid latitude: $latitude" }
        require(GeoDistance.isValidLongitude(longitude)) { "Invalid longitude: $longitude" }
    }
}

/** Structured postal address shared by businesses, events, specials, and trip items. */
data class Address(
    val line1: String,
    val line2: String?,
    val city: String,
    val state: String,
    val postalCode: String,
    val country: String,
)
