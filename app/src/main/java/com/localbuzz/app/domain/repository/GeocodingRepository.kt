package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationSelection

/**
 * Text-search and manual-entry geocoding, kept as its own interface (rather
 * than folded directly into [LocationRepository]) so a future Places API/
 * other provider can replace [com.localbuzz.app.data.repository.AndroidGeocoderRepository]
 * without touching call sites — the initial implementation uses the platform
 * `android.location.Geocoder`, which is not guaranteed present on every
 * device (APP_SPEC.md).
 */
interface GeocodingRepository {
    /** Empty/blank [query] returns an empty success list. A device with no
     * `Geocoder` backend returns [com.localbuzz.app.domain.error.DomainError.BackendUnavailable]. */
    suspend fun search(query: String): DomainResult<List<LocationSelection>>

    /** Best-effort forward geocode of a manual city/state/country/ZIP entry.
     * Returns null when no match is found — the caller still saves a
     * label-only [LocationSelection] with `geo = null` in that case. */
    suspend fun resolveManual(
        city: String,
        state: String?,
        country: String,
        postalCode: String?,
    ): LocationSelection?

    /** Best-effort reverse geocode of a device fix into a city/state/country
     * label — used by [LocationRepository.getCurrentDeviceLocation] to turn
     * raw coordinates into a human-readable [LocationSelection.label]. Never
     * fails the overall device-location flow: returns null on any geocoder
     * error rather than propagating one. */
    suspend fun reverseGeocode(geo: GeoLocation): LocationSelection?
}
