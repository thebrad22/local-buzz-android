package com.localbuzz.app.data.datasource.eventdiscovery

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.core.location.Geohash
import com.localbuzz.app.data.repository.ExternalEventDiscoveryRepositoryImpl
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Best-effort "has anyone triggered event discovery for this location in the
 * last week" gate, keyed on a coarse geohash bucket rather than per-user --
 * whichever signed-in user opens a given location first each week wins a
 * Firestore-transaction race to claim `discoveryRuns/{locationKey}` and pays
 * for that one Gemini call; every other user who opens the same location
 * before the bucket goes stale again just sees the cached results
 * [ExternalEventDiscoveryRepositoryImpl] already published there. Deliberately
 * a client-side transaction, not a scheduled Cloud Function -- this project
 * has no deployed Functions (Spark plan; see [ExternalEventDiscoveryRepositoryImpl]'s
 * doc comment), so there is no central place a real weekly cron could run
 * today.
 *
 * Never surfaces failures to its caller -- a lost claim race, a Firestore
 * error, or Gemini being unavailable are all just "don't discover this time,"
 * never something that should block or error the location-open flow that
 * triggers this (`HomeViewModel`/`ExploreViewModel`'s `applyLocationInternals`).
 */
class LocationDiscoveryTrigger @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
    private val eventDiscoveryRepository: ExternalEventDiscoveryRepositoryImpl,
    private val clock: Clock = Clock.systemUTC(),
) {

    suspend fun maybeTriggerWeeklyDiscovery(locationLabel: String, geo: GeoLocation) {
        if (!firebaseAvailability.isConfigured) return
        if (locationLabel.isBlank() || locationLabel.length > MAX_LABEL_LENGTH) return

        withContext(dispatcherProvider.io) {
            runCatching {
                if (claimLocation(locationLabel, geo)) {
                    runDiscovery(locationLabel, geo)
                }
            }.onFailure { Log.e(TAG, "maybeTriggerWeeklyDiscovery: threw", it) }
        }
    }

    /** `true` when this call won the claim (missing doc, or one older than [STALE_AFTER_DAYS]) -- `false` means another user already refreshed this bucket recently. */
    private suspend fun claimLocation(locationLabel: String, geo: GeoLocation): Boolean {
        val ref = firestoreLazy.get().collection(COLLECTION).document(locationKey(geo))
        val now = Instant.now(clock)

        return firestoreLazy.get().runTransaction { tx ->
            val snap = tx.get(ref)
            val lastRunAt = snap.getTimestamp(FIELD_LAST_RUN_AT)?.toDate()?.toInstant()
            val isStale = lastRunAt == null || lastRunAt.isBefore(now.minus(STALE_AFTER_DAYS, ChronoUnit.DAYS))
            if (isStale) {
                tx.set(
                    ref,
                    mapOf(FIELD_LAST_RUN_AT to FieldValue.serverTimestamp(), FIELD_LOCATION_LABEL to locationLabel),
                    SetOptions.merge(),
                )
            }
            isStale
        }.await()
    }

    /** Mirrors `ExternalBusinessDiscoveryRepositoryImpl.triggerEventDiscovery`'s request shape (today -> +30 days, blank `tripId` since results publish directly, not to a trip). */
    private suspend fun runDiscovery(locationLabel: String, geo: GeoLocation) {
        val today = LocalDate.now(clock)
        val request = EventDiscoverySearchRequest(
            tripId = "",
            destinationLabel = locationLabel,
            destinationGeo = geo,
            destinationTimezone = "UTC",
            startDate = today,
            endDate = today.plusDays(SEARCH_WINDOW_DAYS),
            radiusMiles = SEARCH_RADIUS_MILES,
        )
        val result = runCatching { eventDiscoveryRepository.searchEvents(request) }
            .onFailure { Log.e(TAG, "runDiscovery: threw", it) }
            .getOrNull()
        if (result is DomainResult.Failure) {
            Log.w(TAG, "runDiscovery: failed -- ${result.error}")
        }
    }

    private fun locationKey(geo: GeoLocation) = Geohash.encode(geo.latitude, geo.longitude, precision = LOCATION_KEY_PRECISION)

    private companion object {
        const val TAG = "LocationDiscoveryTrigger"
        const val COLLECTION = "discoveryRuns"
        const val FIELD_LAST_RUN_AT = "lastRunAt"
        const val FIELD_LOCATION_LABEL = "locationLabel"
        const val MAX_LABEL_LENGTH = 200
        const val STALE_AFTER_DAYS = 7L
        const val SEARCH_WINDOW_DAYS = 30L
        const val SEARCH_RADIUS_MILES = 25.0
        /** ~0.61km geohash cells (`Geohash.kt`'s own precision table) -- coarse enough that nearby users share one weekly-discovery bucket instead of each re-triggering for a slightly different point. */
        const val LOCATION_KEY_PRECISION = 6
    }
}
