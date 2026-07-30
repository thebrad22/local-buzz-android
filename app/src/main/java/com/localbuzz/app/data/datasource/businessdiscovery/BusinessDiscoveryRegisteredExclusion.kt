package com.localbuzz.app.data.datasource.businessdiscovery

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import dagger.Lazy
import javax.inject.Inject

/**
 * Drops any discovered candidate that actually matches a business already
 * registered on LocalBuzz — port of `functions/src/services/businessDiscovery/excludeRegisteredBusinesses.ts`,
 * but *more* accurate than the server version: that file falls back to a
 * straight-line, up-to-500-document scan because there's no Geohash port in
 * TypeScript, whereas Android already has [GeoQueryExecutor] (the same
 * bounded geohash query Explore/Home use for `businesses`/`events`/`specials`),
 * so this uses a real bounded geo query instead.
 */
class BusinessDiscoveryRegisteredExclusion @Inject constructor(
    private val firestoreLazy: Lazy<FirebaseFirestore>,
) {

    suspend fun exclude(
        candidates: List<DiscoveredBusinessCandidate>,
        destinationLatitude: Double,
        destinationLongitude: Double,
        radiusMiles: Double,
    ): List<DiscoveredBusinessCandidate> {
        if (candidates.isEmpty()) return candidates

        val registered = fetchNearbyActiveBusinesses(destinationLatitude, destinationLongitude, radiusMiles)
        if (registered.isEmpty()) return candidates

        return candidates.filterNot { candidate ->
            val candidateName = normalizeName(candidate.name)
            registered.any { business ->
                if (business.normalizedName != candidateName) return@any false
                if (candidate.latitude != null && candidate.longitude != null && business.latitude != null && business.longitude != null) {
                    GeoDistance.haversineDistanceMiles(candidate.latitude, candidate.longitude, business.latitude, business.longitude) <= SAME_PLACE_DISTANCE_MILES
                } else {
                    // Coordinates missing on one side -- a matching name is still a meaningful signal, so treat it as the same place.
                    true
                }
            }
        }
    }

    private suspend fun fetchNearbyActiveBusinesses(
        destinationLatitude: Double,
        destinationLongitude: Double,
        radiusMiles: Double,
    ): List<RegisteredBusinessSummary> {
        val collection = firestoreLazy.get().collection(FirestorePaths.BUSINESSES)
        val page = GeoQueryExecutor.queryWithinRadius(
            collection = collection,
            applyFilters = { it.whereEqualTo("status", "active") },
            centerLatitude = destinationLatitude,
            centerLongitude = destinationLongitude,
            radiusMiles = radiusMiles + FETCH_BUFFER_MILES,
            limit = MAX_ACTIVE_BUSINESSES_SCANNED,
        )
        return page.matches.map { match ->
            val doc = match.document
            val normalizedName = doc.getString("normalizedName") ?: normalizeName(doc.getString("name") ?: "")
            val geo = doc.getGeoPoint("geo")
            RegisteredBusinessSummary(normalizedName = normalizedName, latitude = geo?.latitude, longitude = geo?.longitude)
        }
    }

    private data class RegisteredBusinessSummary(
        val normalizedName: String,
        val latitude: Double?,
        val longitude: Double?,
    )

    private companion object {
        /** How close (miles) a candidate's coordinates must be to an existing business before it's treated as the same place, when both have coordinates. */
        const val SAME_PLACE_DISTANCE_MILES = 0.25
        /** How much wider than the search radius to fetch existing businesses from, so a candidate near the edge of the search radius still gets compared against a nearby registered business just outside it. */
        const val FETCH_BUFFER_MILES = 5.0
        const val MAX_ACTIVE_BUSINESSES_SCANNED = 500

        fun normalizeName(value: String): String =
            value.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    }
}
