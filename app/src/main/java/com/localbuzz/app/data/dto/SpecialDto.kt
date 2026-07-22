package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class SpecialDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var ownerUid: String = "",
    var businessId: String = "",
    var title: String = "",
    var normalizedTitle: String = "",
    var description: String? = null,
    var imageUrl: String? = null,
    var originalPrice: Double? = null,
    var offerPrice: Double? = null,
    var currency: String? = null,
    var couponCode: String? = null,
    var terms: String? = null,
    var startsAt: Timestamp? = null,
    var expiresAt: Timestamp? = null,
    var redemptionUrl: String? = null,
    var redemptionInstructions: String? = null,
    var inStore: Boolean = true,
    var online: Boolean = false,
    var quantityCap: Long? = null,
    var address: AddressDto? = null,
    var geo: GeoPoint? = null,
    var geohash: String? = null,
    var city: String? = null,
    var state: String? = null,
    var country: String? = null,
    var timezone: String? = null,
    var status: String = "draft",
    var sponsored: Boolean = false,
    var popularityScore: Double = 0.0,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
    var publishedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
