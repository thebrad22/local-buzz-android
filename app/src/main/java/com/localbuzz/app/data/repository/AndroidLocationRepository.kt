package com.localbuzz.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.localbuzz.app.core.location.Geohash
import com.localbuzz.app.core.location.LocationProvider
import com.localbuzz.app.core.location.LocationResult as CoreLocationResult
import com.localbuzz.app.core.location.TimezoneResolver
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.repository.LocationRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * The onboarding/Home-facing location abstraction — composes
 * [LocationProvider] (raw device location), [GeocodingRepository] (search,
 * manual resolution, reverse geocoding), and [TimezoneResolver].
 */
class AndroidLocationRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val locationProvider: LocationProvider,
    private val geocodingRepository: GeocodingRepository,
    private val timezoneResolver: TimezoneResolver,
) : LocationRepository {

    override suspend fun getCurrentDeviceLocation(): LocationFetchResult {
        val permissionState = currentPermissionState()
        if (permissionState == LocationPermissionState.NOT_REQUESTED ||
            permissionState == LocationPermissionState.DENIED
        ) {
            return LocationFetchResult.PermissionDenied
        }

        return when (val result = locationProvider.getCurrentLocation()) {
            is CoreLocationResult.PermissionNotGranted -> LocationFetchResult.PermissionDenied
            CoreLocationResult.Unavailable -> LocationFetchResult.Unavailable
            is CoreLocationResult.Available -> buildDeviceSelection(result, permissionState)
        }
    }

    private suspend fun buildDeviceSelection(
        result: CoreLocationResult.Available,
        permissionState: LocationPermissionState,
    ): LocationFetchResult {
        val geo = GeoLocation(result.point.latitude, result.point.longitude)
        val reverse = geocodingRepository.reverseGeocode(geo)
        val timezone = timezoneResolver.resolve(geo)
        val accuracy = if (permissionState == LocationPermissionState.GRANTED_PRECISE) {
            LocationAccuracyCategory.PRECISE
        } else {
            LocationAccuracyCategory.APPROXIMATE
        }
        val selection = LocationSelection(
            label = reverse?.label ?: "Current location",
            geo = geo,
            geohash = Geohash.encode(geo.latitude, geo.longitude),
            city = reverse?.city,
            state = reverse?.state,
            country = reverse?.country,
            postalCode = reverse?.postalCode,
            timezone = timezone,
            source = LocationSource.DEVICE,
            accuracyCategory = accuracy,
        )
        return LocationFetchResult.Success(selection)
    }

    override suspend fun searchByQuery(query: String): DomainResult<List<LocationSelection>> =
        geocodingRepository.search(query)

    override suspend fun resolveManual(
        city: String,
        state: String?,
        country: String,
        postalCode: String?,
    ): LocationSelection {
        geocodingRepository.resolveManual(city, state, country, postalCode)?.let { return it }
        // Coordinates couldn't be resolved — save a label-only location
        // rather than failing (APP_SPEC.md's manual-location fallback).
        val label = listOfNotNull(city, state ?: country).joinToString(", ")
        return LocationSelection(
            label = label,
            geo = null,
            geohash = null,
            city = city,
            state = state,
            country = country,
            postalCode = postalCode,
            timezone = null,
            source = LocationSource.MANUAL,
            accuracyCategory = LocationAccuracyCategory.UNKNOWN,
        )
    }

    override fun currentPermissionState(): LocationPermissionState {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return when {
            hasFine -> LocationPermissionState.GRANTED_PRECISE
            hasCoarse -> LocationPermissionState.GRANTED_APPROXIMATE
            else -> LocationPermissionState.DENIED
        }
    }
}
