package com.localbuzz.app.data.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.GeoPoint

data class NotificationPreferencesDto @JvmOverloads constructor(
    var savedEventReminders: Boolean = true,
    var eventChanges: Boolean = true,
    var expiringSpecials: Boolean = true,
    var weekendRecommendations: Boolean = true,
    var buzzReplies: Boolean = true,
    var businessVerification: Boolean = true,
    var businessPostExpiration: Boolean = true,
    var tripReminders: Boolean = true,
    var marketing: Boolean = false,
)

data class PrivateProfileDto @JvmOverloads constructor(
    var schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    var dateOfBirth: String? = null,
    var gender: String? = null,
    var homeLocationLabel: String? = null,
    var homeGeo: GeoPoint? = null,
    var homeGeohash: String? = null,
    var homeCity: String? = null,
    var homeState: String? = null,
    var homeCountry: String? = null,
    var timezone: String? = null,
    var searchRadiusMiles: Long = 25,
    var interests: List<String> = emptyList(),
    var notificationPreferences: NotificationPreferencesDto = NotificationPreferencesDto(),
    var recentLocationLabels: List<String> = emptyList(),
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
