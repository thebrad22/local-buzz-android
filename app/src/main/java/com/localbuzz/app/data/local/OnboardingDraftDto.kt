package com.localbuzz.app.data.local

import kotlinx.serialization.Serializable

/**
 * The DataStore-persisted shape of an in-progress onboarding draft —
 * `@Serializable` on purpose (kept in `data/local`, not `domain/model`, so
 * `kotlinx.serialization` never touches the domain layer, matching this
 * codebase's existing convention). Mirrors
 * [com.localbuzz.app.domain.model.OnboardingProgress] field-for-field; see
 * `OnboardingDraftMapper.kt` for the two-way mapping.
 */
@Serializable
data class OnboardingDraftDto(
    val currentStepIndex: Int = 0,
    val displayName: String = "",
    val photoLocalPath: String? = null,
    val photoRemoteUrl: String? = null,
    val locationLabel: String? = null,
    val locationLatitude: Double? = null,
    val locationLongitude: Double? = null,
    val locationGeohash: String? = null,
    val locationCity: String? = null,
    val locationState: String? = null,
    val locationCountry: String? = null,
    val locationPostalCode: String? = null,
    val locationTimezone: String? = null,
    val locationSource: String? = null,
    val locationAccuracyCategory: String? = null,
    val locationDeferred: Boolean = false,
    val searchRadiusMiles: Int = 25,
    val interestIds: Set<String> = emptySet(),
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val customGenderText: String? = null,
    val savedEventReminders: Boolean = true,
    val eventChanges: Boolean = true,
    val expiringSpecials: Boolean = true,
    val weekendRecommendations: Boolean = true,
    val buzzReplies: Boolean = true,
    val businessVerification: Boolean = true,
    val businessPostExpiration: Boolean = true,
    val tripReminders: Boolean = true,
    val marketing: Boolean = false,
    val notificationPermissionRequested: Boolean = false,
)
