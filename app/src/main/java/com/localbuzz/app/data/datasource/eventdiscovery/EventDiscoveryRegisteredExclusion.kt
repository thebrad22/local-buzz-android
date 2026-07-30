package com.localbuzz.app.data.datasource.eventdiscovery

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import dagger.Lazy
import java.time.Duration
import javax.inject.Inject

/**
 * Drops any discovered candidate that actually matches an event already
 * published on LocalBuzz -- direct port of
 * [com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryRegisteredExclusion]'s
 * shape, matching on normalized title (+ start-time proximity, since two
 * different events can share a venue/name) instead of business name.
 */
class EventDiscoveryRegisteredExclusion @Inject constructor(
    private val firestoreLazy: Lazy<FirebaseFirestore>,
) {

    suspend fun exclude(
        candidates: List<DiscoveredEventCandidate>,
        destinationLatitude: Double,
        destinationLongitude: Double,
        radiusMiles: Double,
    ): List<DiscoveredEventCandidate> {
        if (candidates.isEmpty()) return candidates

        val registered = fetchNearbyPublishedEvents(destinationLatitude, destinationLongitude, radiusMiles)
        if (registered.isEmpty()) return candidates

        return candidates.filterNot { candidate ->
            val candidateTitle = normalizeTitle(candidate.title)
            registered.any { event ->
                if (event.normalizedTitle != candidateTitle) return@any false
                if (Duration.between(event.startAt, candidate.startAt).abs() > SAME_EVENT_TIME_WINDOW) return@any false
                if (candidate.latitude != null && candidate.longitude != null && event.latitude != null && event.longitude != null) {
                    GeoDistance.haversineDistanceMiles(candidate.latitude, candidate.longitude, event.latitude, event.longitude) <= SAME_PLACE_DISTANCE_MILES
                } else {
                    // Coordinates missing on one side -- a matching title + close start time is still a meaningful signal.
                    true
                }
            }
        }
    }

    private suspend fun fetchNearbyPublishedEvents(
        destinationLatitude: Double,
        destinationLongitude: Double,
        radiusMiles: Double,
    ): List<RegisteredEventSummary> {
        val collection = firestoreLazy.get().collection(FirestorePaths.EVENTS)
        val page = GeoQueryExecutor.queryWithinRadius(
            collection = collection,
            applyFilters = { it.whereEqualTo("status", "published") },
            centerLatitude = destinationLatitude,
            centerLongitude = destinationLongitude,
            radiusMiles = radiusMiles + FETCH_BUFFER_MILES,
            limit = MAX_PUBLISHED_EVENTS_SCANNED,
        )
        return page.matches.mapNotNull { match ->
            val doc = match.document
            val title = doc.getString("normalizedTitle") ?: doc.getString("title")?.let { normalizeTitle(it) } ?: return@mapNotNull null
            val startAt = doc.getTimestamp("startAt")?.toInstant() ?: return@mapNotNull null
            val geo = doc.getGeoPoint("geo")
            RegisteredEventSummary(normalizedTitle = title, startAt = startAt, latitude = geo?.latitude, longitude = geo?.longitude)
        }
    }

    private data class RegisteredEventSummary(
        val normalizedTitle: String,
        val startAt: java.time.Instant,
        val latitude: Double?,
        val longitude: Double?,
    )

    private companion object {
        const val SAME_PLACE_DISTANCE_MILES = 0.25
        const val FETCH_BUFFER_MILES = 5.0
        const val MAX_PUBLISHED_EVENTS_SCANNED = 500
        val SAME_EVENT_TIME_WINDOW: Duration = Duration.ofHours(12)

        fun normalizeTitle(value: String): String =
            value.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    }
}
