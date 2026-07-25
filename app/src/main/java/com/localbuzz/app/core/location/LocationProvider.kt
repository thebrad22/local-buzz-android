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
 * Feature code (Home's location selector, Explore, Trips, onboarding's
 * Location step via [com.localbuzz.app.domain.repository.LocationRepository])
 * depends on this interface, never on `FusedLocationProviderClient` directly
 * — see [FusedLocationProvider] for the real implementation.
 */
interface LocationProvider {
    suspend fun getCurrentLocation(): LocationResult
}
