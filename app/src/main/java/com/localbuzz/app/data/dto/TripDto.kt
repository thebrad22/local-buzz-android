package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class TripDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var ownerUid: String = "",
    var name: String = "",
    var destinationLabel: String? = null,
    var destinationGeo: GeoPoint? = null,
    var destinationGeohash: String? = null,
    var destinationCity: String? = null,
    var destinationState: String? = null,
    var destinationCountry: String? = null,
    var timezone: String? = null,
    // ISO local dates (yyyy-MM-dd) — date-only, no time-of-day or zone.
    var startDate: String = "",
    var endDate: String = "",
    var interests: List<String> = emptyList(),
    var travelerType: String? = null,
    var budget: String? = null,
    var pace: String = "balanced",
    var transportMode: String = "mixed",
    var status: String = "active",
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
