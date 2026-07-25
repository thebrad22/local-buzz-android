package com.localbuzz.app.data.repository

import android.content.Context
import android.location.Address
import android.location.Geocoder
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.location.Geohash
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.repository.GeocodingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

/**
 * Uses the platform `android.location.Geocoder` — not guaranteed present on
 * every device (some AOSP-based builds ship without a geocoder backend), so
 * every call checks [Geocoder.isPresent] first (APP_SPEC.md). Designed as a
 * replaceable abstraction: a future chunk could add a Google Places-backed
 * implementation of [GeocodingRepository] without touching call sites.
 *
 * Deliberately uses the blocking `getFromLocationName`/`getFromLocation`
 * overloads (deprecated in API 33 in favor of a listener-based callback)
 * rather than branching on API level for the newer async API — both remain
 * fully functional through the API levels this app supports (26-36), and a
 * single code path is simpler to verify correct than two.
 */
class AndroidGeocoderRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatcherProvider: DispatcherProvider,
) : GeocodingRepository {

    override suspend fun search(query: String): DomainResult<List<LocationSelection>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return DomainResult.Success(emptyList())

        return withContext(dispatcherProvider.io) {
            val geocoder = geocoderOrNull() ?: return@withContext DomainResult.Failure(DomainError.BackendUnavailable)
            val addresses = runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(trimmed, MAX_SEARCH_RESULTS)
            }.getOrNull().orEmpty()
            DomainResult.Success(addresses.mapNotNull { it.toLocationSelection(LocationSource.GEOCODER) })
        }
    }

    override suspend fun resolveManual(
        city: String,
        state: String?,
        country: String,
        postalCode: String?,
    ): LocationSelection? {
        val query = listOfNotNull(city, state, country, postalCode).joinToString(", ")
        return withContext(dispatcherProvider.io) {
            val geocoder = geocoderOrNull() ?: return@withContext null
            val address = runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, 1)
            }.getOrNull().orEmpty().firstOrNull()
            address?.toLocationSelection(LocationSource.MANUAL)
        }
    }

    override suspend fun reverseGeocode(geo: GeoLocation): LocationSelection? = withContext(dispatcherProvider.io) {
        val geocoder = geocoderOrNull() ?: return@withContext null
        val address = runCatching {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(geo.latitude, geo.longitude, 1)
        }.getOrNull().orEmpty().firstOrNull()
        address?.toLocationSelection(LocationSource.DEVICE)
    }

    private fun geocoderOrNull(): Geocoder? {
        if (!Geocoder.isPresent()) return null
        return Geocoder(context, Locale.getDefault())
    }

    private fun Address.toLocationSelection(source: LocationSource): LocationSelection? {
        if (!hasLatitude() || !hasLongitude()) return null
        val geo = GeoLocation(latitude, longitude)
        val city = locality ?: subAdminArea
        val label = listOfNotNull(city, adminArea ?: countryName).joinToString(", ").ifBlank { countryName ?: "Unknown location" }
        return LocationSelection(
            label = label,
            geo = geo,
            geohash = Geohash.encode(geo.latitude, geo.longitude),
            city = city,
            state = adminArea,
            country = countryName,
            postalCode = postalCode,
            timezone = null,
            source = source,
            accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
        )
    }

    private companion object {
        const val MAX_SEARCH_RESULTS = 5
    }
}
