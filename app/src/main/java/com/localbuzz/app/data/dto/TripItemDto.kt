package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class ExternalEventSnapshotDto @JvmOverloads constructor(
    var title: String = "",
    var description: String? = null,
    var imageUrl: String? = null,
    var sourceUrl: String? = null,
    var sourceName: String? = null,
)

data class TripItemDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var type: String = "custom",
    var eventId: String? = null,
    var externalEventSnapshot: ExternalEventSnapshotDto? = null,
    var title: String = "",
    // ISO local date (yyyy-MM-dd) — date-only.
    var date: String? = null,
    var startTime: String? = null,
    var endTime: String? = null,
    var timezone: String? = null,
    var venueName: String? = null,
    var address: AddressDto? = null,
    var geo: GeoPoint? = null,
    var costLabel: String? = null,
    var sourceType: String = "user_submitted",
    var sourceUrl: String? = null,
    var sourceName: String? = null,
    var verificationStatus: String = "unverified",
    var notes: String? = null,
    var sortOrder: Long = 0,
    var isFixed: Boolean = false,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
