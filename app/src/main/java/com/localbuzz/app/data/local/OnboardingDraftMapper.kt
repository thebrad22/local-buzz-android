package com.localbuzz.app.data.local

import com.localbuzz.app.domain.model.GenderOption
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.OnboardingProgress

fun OnboardingProgress.toDraftDto(): OnboardingDraftDto = OnboardingDraftDto(
    currentStepIndex = currentStepIndex,
    displayName = displayName,
    photoLocalPath = photoLocalPath,
    photoRemoteUrl = photoRemoteUrl,
    locationLabel = locationSelection?.label,
    locationLatitude = locationSelection?.geo?.latitude,
    locationLongitude = locationSelection?.geo?.longitude,
    locationGeohash = locationSelection?.geohash,
    locationCity = locationSelection?.city,
    locationState = locationSelection?.state,
    locationCountry = locationSelection?.country,
    locationPostalCode = locationSelection?.postalCode,
    locationTimezone = locationSelection?.timezone,
    locationSource = locationSelection?.source?.name,
    locationAccuracyCategory = locationSelection?.accuracyCategory?.name,
    locationDeferred = locationSelection?.source == LocationSource.DEFERRED,
    searchRadiusMiles = searchRadiusMiles,
    interestIds = interestIds,
    dateOfBirth = dateOfBirth,
    gender = gender?.id,
    customGenderText = customGenderText,
    savedEventReminders = notificationPreferences.savedEventReminders,
    eventChanges = notificationPreferences.eventChanges,
    expiringSpecials = notificationPreferences.expiringSpecials,
    weekendRecommendations = notificationPreferences.weekendRecommendations,
    buzzReplies = notificationPreferences.buzzReplies,
    businessVerification = notificationPreferences.businessVerification,
    businessPostExpiration = notificationPreferences.businessPostExpiration,
    tripReminders = notificationPreferences.tripReminders,
    marketing = notificationPreferences.marketing,
    notificationPermissionRequested = notificationPermissionRequested,
)

fun OnboardingDraftDto.toDomain(): OnboardingProgress = OnboardingProgress(
    currentStepIndex = currentStepIndex,
    displayName = displayName,
    photoLocalPath = photoLocalPath,
    photoRemoteUrl = photoRemoteUrl,
    locationSelection = toLocationSelectionOrNull(),
    searchRadiusMiles = searchRadiusMiles,
    interestIds = interestIds,
    dateOfBirth = dateOfBirth,
    gender = GenderOption.fromId(gender),
    customGenderText = customGenderText,
    notificationPreferences = NotificationPreferences(
        savedEventReminders = savedEventReminders,
        eventChanges = eventChanges,
        expiringSpecials = expiringSpecials,
        weekendRecommendations = weekendRecommendations,
        buzzReplies = buzzReplies,
        businessVerification = businessVerification,
        businessPostExpiration = businessPostExpiration,
        tripReminders = tripReminders,
        marketing = marketing,
    ),
    notificationPermissionRequested = notificationPermissionRequested,
)

private fun OnboardingDraftDto.toLocationSelectionOrNull(): LocationSelection? {
    if (locationLabel == null) return null
    val geo = if (locationLatitude != null && locationLongitude != null) {
        GeoLocation(locationLatitude, locationLongitude)
    } else {
        null
    }
    return LocationSelection(
        label = locationLabel,
        geo = geo,
        geohash = locationGeohash,
        city = locationCity,
        state = locationState,
        country = locationCountry,
        postalCode = locationPostalCode,
        timezone = locationTimezone,
        source = locationSource?.let { name -> LocationSource.entries.firstOrNull { it.name == name } }
            ?: LocationSource.DEFERRED,
        accuracyCategory = locationAccuracyCategory?.let { name ->
            LocationAccuracyCategory.entries.firstOrNull { it.name == name }
        } ?: LocationAccuracyCategory.UNKNOWN,
    )
}
