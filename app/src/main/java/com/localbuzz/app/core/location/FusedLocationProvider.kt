package com.localbuzz.app.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Real Play Services-backed [LocationProvider] — never requests runtime
 * permission itself (only checks whether it's already granted), and never
 * requests continuous updates (a single one-shot fix per call, matching
 * APP_SPEC.md's "do not continuously track the user").
 */
class FusedLocationProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocationProvider {

    // Lint's MissingPermission checker doesn't trace the permission check
    // through hasLocationPermission() (a separate private method combining
    // two checkSelfPermission calls with ||) back to these call sites, even
    // though the guard above unconditionally returns before either call
    // below can run without a granted permission — a documented false
    // positive for this exact "check via helper, then call" shape. The
    // runtime SecurityException guard in runCatchingLocation() below is the
    // real defense against a permission revoked mid-call anyway.
    @Suppress("MissingPermission")
    override suspend fun getCurrentLocation(): LocationResult {
        if (!hasLocationPermission()) return LocationResult.PermissionNotGranted
        if (!isLocationServicesEnabled()) return LocationResult.Unavailable

        val client = LocationServices.getFusedLocationProviderClient(context)

        // Prefer a recent last-known fix (fast, no new GPS/network fix
        // needed) — only request a fresh one when there isn't one.
        val lastKnown = runCatchingLocation { client.lastLocation.await() }
        if (lastKnown != null) {
            return LocationResult.Available(LocationPoint(lastKnown.latitude, lastKnown.longitude))
        }

        val fresh = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            val cancellationTokenSource = CancellationTokenSource()
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .build()
            runCatchingLocation { client.getCurrentLocation(request, cancellationTokenSource.token).await() }
        }
        return fresh?.let { LocationResult.Available(LocationPoint(it.latitude, it.longitude)) }
            ?: LocationResult.Unavailable
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    private fun isLocationServicesEnabled(): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return LocationManagerCompat.isLocationEnabled(locationManager)
    }

    /** A `SecurityException` can still race here (permission revoked between
     * the check above and the actual call) — treated as "no location"
     * rather than crashing. */
    private suspend fun runCatchingLocation(block: suspend () -> android.location.Location?): android.location.Location? =
        try {
            block()
        } catch (error: SecurityException) {
            null
        }

    private companion object {
        const val FRESH_FIX_TIMEOUT_MS = 15_000L
    }
}
