package com.localbuzz.app.domain.model

import java.time.Instant

/** Structured notification-preferences map — `users/{uid}/private/profile.notificationPreferences`. */
data class NotificationPreferences(
    val savedEventReminders: Boolean = true,
    val eventChanges: Boolean = true,
    val expiringSpecials: Boolean = true,
    val weekendRecommendations: Boolean = true,
    val buzzReplies: Boolean = true,
    val businessVerification: Boolean = true,
    val businessPostExpiration: Boolean = true,
    val tripReminders: Boolean = true,
    val marketing: Boolean = false,
)

/**
 * `users/{uid}/private/profile` — owner-only. Never copy [dateOfBirth] or
 * [gender] into [PublicProfile] or any publicly readable document
 * (APP_SPEC.md §8, SECURITY.md).
 */
data class PrivateProfile(
    val uid: String,
    val schemaVersion: Int,
    val dateOfBirth: String?,
    val gender: String?,
    val homeLocationLabel: String?,
    val homeGeo: GeoLocation?,
    val homeGeohash: String?,
    val homeCity: String?,
    val homeState: String?,
    val homeCountry: String?,
    val timezone: String?,
    val searchRadiusMiles: Int,
    val interests: List<String>,
    val notificationPreferences: NotificationPreferences,
    val recentLocationLabels: List<String>,
    val createdAt: Instant?,
    val updatedAt: Instant?,
) {
    companion object {
        const val MIN_SEARCH_RADIUS_MILES = 1
        const val MAX_SEARCH_RADIUS_MILES = 100
        const val MAX_INTERESTS = 20
        const val MAX_RECENT_LOCATIONS = 10
    }
}
