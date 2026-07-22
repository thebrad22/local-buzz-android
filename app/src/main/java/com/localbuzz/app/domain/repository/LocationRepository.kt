package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection

/**
 * The onboarding/Home-facing location abstraction — composes
 * [com.localbuzz.app.core.location.LocationProvider] (raw device location),
 * [GeocodingRepository] (search + manual resolution), and
 * [com.localbuzz.app.core.location.TimezoneResolver]. Feature code depends on
 * this, never on Play Services or `Geocoder` types directly.
 */
interface LocationRepository {
    /** Requests a fresh/last-known device location. Never requests runtime
     * permission itself — callers check [currentPermissionState] and trigger
     * the Android permission request separately, per APP_SPEC.md's "request
     * only after the user taps Use current location". */
    suspend fun getCurrentDeviceLocation(): LocationFetchResult

    /** Debounced by the caller (UI layer), not here. Empty/blank query returns
     * an empty list rather than an error. */
    suspend fun searchByQuery(query: String): DomainResult<List<LocationSelection>>

    /** Always succeeds with a [LocationSelection] — [LocationSelection.geo]
     * is null if coordinates couldn't be resolved (APP_SPEC.md's
     * label-only-location fallback), never a failure. */
    suspend fun resolveManual(
        city: String,
        state: String?,
        country: String,
        postalCode: String?,
    ): LocationSelection

    fun currentPermissionState(): LocationPermissionState
}
