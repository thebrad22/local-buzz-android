package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

data class BuzzChannelDto @JvmOverloads constructor(
    @DocumentId var id: String = "",
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var name: String = "",
    var locationLabel: String? = null,
    var city: String? = null,
    var state: String? = null,
    var country: String? = null,
    var center: GeoPoint? = null,
    var geohash: String? = null,
    var radiusMiles: Long? = null,
    var status: String = "active",
    var slowModeSeconds: Long = 0,
    var minimumAccountAgeHours: Long = 0,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
