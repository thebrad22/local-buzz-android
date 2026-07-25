package com.localbuzz.app.data.local

import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import kotlinx.serialization.Serializable

/**
 * DataStore-persisted shape of a [LocationSelection] — `@Serializable` on
 * purpose, kept in `data/local` (not `domain/model`) so `kotlinx.serialization`
 * never touches the domain layer, matching `OnboardingDraftDto`'s existing
 * convention.
 */
@Serializable
data class LocationSelectionDto(
    val label: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val geohash: String? = null,
    val city: String? = null,
    val state: String? = null,
    val country: String? = null,
    val postalCode: String? = null,
    val timezone: String? = null,
    val source: String = LocationSource.MANUAL.name,
    val accuracyCategory: String = LocationAccuracyCategory.UNKNOWN.name,
)

/** The full local-only Home preferences blob — one JSON value under one
 * DataStore key (see `HomeLocationStore.kt`). */
@Serializable
data class HomeLocationDraftDto(
    val activeLocation: LocationSelectionDto? = null,
    val activeRadiusMiles: Int? = null,
    val recentLocations: List<LocationSelectionDto> = emptyList(),
    val selectedCategoryChipId: String = "all",
    val lastSuccessfulRefreshEpochMillis: Long? = null,
)

fun LocationSelection.toDto(): LocationSelectionDto = LocationSelectionDto(
    label = label,
    latitude = geo?.latitude,
    longitude = geo?.longitude,
    geohash = geohash,
    city = city,
    state = state,
    country = country,
    postalCode = postalCode,
    timezone = timezone,
    source = source.name,
    accuracyCategory = accuracyCategory.name,
)

fun LocationSelectionDto.toDomain(): LocationSelection = LocationSelection(
    label = label,
    geo = if (latitude != null && longitude != null) GeoLocation(latitude, longitude) else null,
    geohash = geohash,
    city = city,
    state = state,
    country = country,
    postalCode = postalCode,
    timezone = timezone,
    source = runCatching { LocationSource.valueOf(source) }.getOrDefault(LocationSource.MANUAL),
    accuracyCategory = runCatching { LocationAccuracyCategory.valueOf(accuracyCategory) }
        .getOrDefault(LocationAccuracyCategory.UNKNOWN),
)
