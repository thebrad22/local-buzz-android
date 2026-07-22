package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class CostDto @JvmOverloads constructor(
    var type: String = "unknown",
    var minAmount: Double? = null,
    var maxAmount: Double? = null,
    var currency: String? = null,
    var displayLabel: String? = null,
)

data class EventDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var ownerUid: String? = null,
    var businessId: String? = null,
    var organizerName: String? = null,
    var title: String = "",
    var normalizedTitle: String = "",
    var description: String? = null,
    var category: String = "other",
    var imageUrl: String? = null,
    var venueName: String? = null,
    var address: AddressDto? = null,
    var geo: GeoPoint? = null,
    var geohash: String? = null,
    var city: String? = null,
    var state: String? = null,
    var country: String? = null,
    var timezone: String? = null,
    var startAt: Timestamp? = null,
    var endAt: Timestamp? = null,
    var recurrence: String? = null,
    var cost: CostDto? = null,
    var ticketUrl: String? = null,
    var familyFriendly: Boolean? = null,
    var ageRestriction: String? = null,
    var capacity: Long? = null,
    var sourceType: String = "business",
    var sourceUrl: String? = null,
    var sourceName: String? = null,
    var sourceRetrievedAt: Timestamp? = null,
    var sourceConfidence: Double? = null,
    var verificationStatus: String = "unverified",
    var status: String = "draft",
    var sponsored: Boolean = false,
    var popularityScore: Double = 0.0,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var publishedAt: Timestamp? = null,
    var cancelledAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
