package com.localbuzz.app.core.location

/** Minimal, dependency-free coordinate pair — avoids exposing an
 * android.location.Location or Play Services type to feature/domain code. */
data class LocationPoint(val latitude: Double, val longitude: Double)

sealed interface LocationResult {
    data class Available(val point: LocationPoint) : LocationResult
    data object Unavailable : LocationResult
    data object PermissionNotGranted : LocationResult
}

/**
 * Feature code (Home's location selector, Explore, Trips) depends on this
 * interface, never on FusedLocationProviderClient directly. No Android
 * location permission is requested in this chunk — [PlaceholderLocationProvider]
 * always reports [LocationResult.Unavailable] until the location chunk wires
 * up Google Play Services Location + a runtime permission flow.
 */
interface LocationProvider {
    suspend fun getCurrentLocation(): LocationResult
}

class PlaceholderLocationProvider @javax.inject.Inject constructor() : LocationProvider {
    override suspend fun getCurrentLocation(): LocationResult = LocationResult.Unavailable
}
