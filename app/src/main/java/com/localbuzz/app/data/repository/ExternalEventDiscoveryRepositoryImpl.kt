package com.localbuzz.app.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.core.location.Geohash
import com.localbuzz.app.data.datasource.eventdiscovery.EventDiscoveryCandidateValidator
import com.localbuzz.app.data.datasource.eventdiscovery.EventDiscoveryQuotaClient
import com.localbuzz.app.data.datasource.eventdiscovery.EventDiscoveryRegisteredExclusion
import com.localbuzz.app.data.datasource.eventdiscovery.gemini.EventExtractionProvider
import com.localbuzz.app.data.datasource.eventdiscovery.gemini.GroundedEventSearchProvider
import com.localbuzz.app.data.mapper.toDomainError
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryCostType
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchResult
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Calls Gemini **directly from the app** instead of the never-deployed
 * `discoverExternalEvents` Cloud Function — same trade-off, and the same
 * reasoning, as [ExternalBusinessDiscoveryRepositoryImpl]'s doc comment
 * (this project stays on the free Spark plan; deploying any Cloud Function
 * requires Blaze). Preserves [ExternalEventDiscoveryRepository]'s existing
 * interface exactly, so [com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryViewModel]'s
 * trip-scoped call site needs no changes.
 *
 * Beyond that trip-scoped use, [searchEvents] also auto-publishes every
 * validated candidate straight into Firestore as a live `published` `Event`
 * doc ([publishDiscoveredEvents]) — mirrors
 * [ExternalBusinessDiscoveryRepositoryImpl.publishDiscoveredBusinesses]
 * exactly, including the geocoding fallback for candidates Gemini didn't
 * give raw coordinates for.
 */
class ExternalEventDiscoveryRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val authLazy: Lazy<FirebaseAuth>,
    private val dispatcherProvider: DispatcherProvider,
    private val searchProvider: GroundedEventSearchProvider,
    private val extractionProvider: EventExtractionProvider,
    private val candidateValidator: EventDiscoveryCandidateValidator,
    private val registeredExclusion: EventDiscoveryRegisteredExclusion,
    private val quotaClient: EventDiscoveryQuotaClient,
    private val eventRepository: EventRepository,
    private val geocodingRepository: GeocodingRepository,
) : ExternalEventDiscoveryRepository {

    override suspend fun searchEvents(request: EventDiscoverySearchRequest): DomainResult<EventDiscoverySearchResult> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        val uid = authLazy.get().currentUser?.uid ?: return DomainResult.Failure(DomainError.NotAuthenticated)
        val validationMessage = validateRequest(request)
        if (validationMessage != null) return DomainResult.Failure(DomainError.Validation(validationMessage))

        return withContext(dispatcherProvider.io) {
            try {
                DomainResult.Success(orchestrate(uid, request))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (quotaExceeded: QuotaExceededSignal) {
                DomainResult.Failure(DomainError.QuotaExceeded)
            } catch (error: Throwable) {
                DomainResult.Failure(error.toDomainError())
            }
        }
    }

    private suspend fun orchestrate(uid: String, request: EventDiscoverySearchRequest): EventDiscoverySearchResult {
        if (!searchProvider.isConfigured) {
            return EventDiscoverySearchResult(
                status = EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED,
                candidates = emptyList(),
                message = "External event search isn't set up yet.",
                quota = quotaClient.peek(uid),
                fromCache = false,
                nextCacheCursor = null,
            )
        }

        val quotaPeek = quotaClient.peek(uid)
        if (quotaPeek.remaining <= 0) throw QuotaExceededSignal
        val consumed = quotaClient.tryConsume(uid)
        if (!consumed.allowed) throw QuotaExceededSignal

        val grounded = searchProvider.search(request) ?: return emptyResult(consumed.state)

        val rawEvents = extractionProvider.extract(grounded, request)
        val validated = candidateValidator.validate(rawEvents, request)
        val finalCandidates = registeredExclusion.exclude(
            validated.candidates,
            request.destinationGeo.latitude,
            request.destinationGeo.longitude,
            request.radiusMiles,
        )
        val rejectedCount = validated.rejectedCount + (validated.candidates.size - finalCandidates.size)

        publishDiscoveredEvents(uid, finalCandidates, request)

        val reconciledCandidates = reconcileWithFirestore(finalCandidates, request)

        val status = when {
            reconciledCandidates.isEmpty() -> EventDiscoveryResultStatus.EMPTY
            rejectedCount > 0 || reconciledCandidates.size < finalCandidates.size -> EventDiscoveryResultStatus.PARTIAL
            else -> EventDiscoveryResultStatus.OK
        }
        val message = when (status) {
            EventDiscoveryResultStatus.EMPTY ->
                if (rawEvents.isNotEmpty()) {
                    "Search found information, but nothing could be verified as a real, dated event."
                } else {
                    "No events were found for this search."
                }
            EventDiscoveryResultStatus.PARTIAL -> "Some results couldn't be fully verified, or were already on LocalBuzz, and were excluded."
            else -> null
        }

        return EventDiscoverySearchResult(
            status = status,
            candidates = reconciledCandidates,
            message = message,
            quota = consumed.state,
            fromCache = false,
            nextCacheCursor = null,
        )
    }

    /**
     * Reads the just-published candidates back from Firestore's own
     * geohash-indexed nearby query instead of trusting Gemini's in-memory
     * response as the results screen's source of truth -- mirrors
     * [ExternalBusinessDiscoveryRepositoryImpl.reconcileWithFirestore]
     * exactly, matching by [DiscoveredEventCandidate.sourceUrl] instead of
     * normalized name since [com.localbuzz.app.domain.model.Event] carries
     * `sourceUrl` but not the discovery-only fields a name match would need.
     * Falls back to the unreconciled [candidates] if the readback query
     * itself fails.
     */
    private suspend fun reconcileWithFirestore(
        candidates: List<DiscoveredEventCandidate>,
        request: EventDiscoverySearchRequest,
    ): List<DiscoveredEventCandidate> {
        if (candidates.isEmpty()) return candidates
        val readback = runCatching {
            eventRepository.queryPublishedEventsNear(
                centerLatitude = request.destinationGeo.latitude,
                centerLongitude = request.destinationGeo.longitude,
                radiusMiles = request.radiusMiles,
                limit = RECONCILE_QUERY_LIMIT,
            )
        }.onFailure { Log.e(TAG, "reconcileWithFirestore: threw", it) }.getOrNull()

        val nearby = (readback as? DomainResult.Success)?.value?.matches
        if (nearby == null) {
            Log.w(TAG, "reconcileWithFirestore: readback failed -- falling back to unreconciled candidates")
            return candidates
        }

        val bySourceUrl = candidates.associateBy { it.sourceUrl }
        return nearby.mapNotNull { it.item.sourceUrl?.let(bySourceUrl::get) }
    }

    private fun emptyResult(quota: EventDiscoveryQuotaState) = EventDiscoverySearchResult(
        status = EventDiscoveryResultStatus.EMPTY,
        candidates = emptyList(),
        message = "No events were found for this search.",
        quota = quota,
        fromCache = false,
        nextCacheCursor = null,
    )

    /** Mirrors [ExternalBusinessDiscoveryRepositoryImpl.publishDiscoveredBusinesses] exactly -- see its doc comment. */
    private suspend fun publishDiscoveredEvents(
        uid: String,
        candidates: List<DiscoveredEventCandidate>,
        request: EventDiscoverySearchRequest,
    ) {
        candidates.forEach { candidate ->
            val located = resolveLocation(candidate, request)
            if (located == null) {
                Log.w(TAG, "publishDiscoveredEvents: skipping '${candidate.title}' -- no coordinates and geocoding found none")
                return@forEach
            }

            val normalizedTitle = candidate.title.trim().lowercase()
            when (
                val result = runCatching {
                    eventRepository.createDiscoveredEvent(
                        ownerUid = uid,
                        title = candidate.title,
                        normalizedTitle = normalizedTitle,
                        description = candidate.description,
                        category = candidate.category ?: EventCategory.OTHER,
                        organizerName = candidate.organizerName,
                        venueName = candidate.venueName,
                        geo = located.geo,
                        geohash = located.geohash,
                        city = located.city,
                        state = located.state,
                        country = located.country,
                        startAt = candidate.startAt,
                        endAt = candidate.endAt,
                        cost = toCost(candidate),
                        ticketUrl = candidate.ticketUrl,
                        sourceUrl = candidate.sourceUrl,
                        sourceName = candidate.sourceName,
                        confidence = candidate.confidence,
                    )
                }.onFailure { Log.e(TAG, "publishDiscoveredEvents: threw for '${candidate.title}'", it) }.getOrNull()
            ) {
                is DomainResult.Success -> Log.d(TAG, "publishDiscoveredEvents: published '${candidate.title}' as ${result.value}")
                is DomainResult.Failure -> Log.e(TAG, "publishDiscoveredEvents: failed for '${candidate.title}' -- ${result.error}")
                null -> Unit
            }
        }
    }

    private fun toCost(candidate: DiscoveredEventCandidate): Cost? {
        val type = when (candidate.costType) {
            EventDiscoveryCostType.FREE -> CostType.FREE
            EventDiscoveryCostType.FIXED -> CostType.FIXED
            EventDiscoveryCostType.RANGE -> CostType.RANGE
            EventDiscoveryCostType.UNKNOWN, null -> return null
        }
        return Cost(type = type, minAmount = candidate.minimumCost, maxAmount = candidate.maximumCost, currency = candidate.currency)
    }

    private data class ResolvedLocation(val geo: GeoLocation, val geohash: String, val city: String?, val state: String?, val country: String?)

    /** Prefers Gemini's own coordinates when present (rare); otherwise forward-geocodes the candidate's venue/address text, qualified with the search destination. `null` when there's nothing to geocode or the geocoder finds nothing. */
    private suspend fun resolveLocation(candidate: DiscoveredEventCandidate, request: EventDiscoverySearchRequest): ResolvedLocation? {
        val latitude = candidate.latitude
        val longitude = candidate.longitude
        if (latitude != null && longitude != null) {
            return ResolvedLocation(GeoLocation(latitude, longitude), Geohash.encode(latitude, longitude), null, null, null)
        }

        val locationText = listOfNotNull(candidate.venueName, candidate.address).joinToString(", ").takeIf { it.isNotBlank() } ?: return null
        val query = "$locationText, ${request.destinationLabel}"
        val match = runCatching { geocodingRepository.search(query) }
            .onFailure { Log.e(TAG, "resolveLocation: geocoding threw for '$query'", it) }
            .getOrNull()
            ?.let { it as? DomainResult.Success }
            ?.value
            ?.firstOrNull { it.geo != null }
            ?: return null

        val geo = match.geo ?: return null
        return ResolvedLocation(geo, match.geohash ?: Geohash.encode(geo.latitude, geo.longitude), match.city, match.state, match.country)
    }

    /** Mirrors `DiscoverExternalEventsRequestSchema`'s bounds; `null` means valid. */
    private fun validateRequest(request: EventDiscoverySearchRequest): String? = when {
        request.destinationLabel.isBlank() || request.destinationLabel.length > 200 -> "Destination is required."
        request.destinationGeo.latitude !in -90.0..90.0 -> "Invalid destination latitude."
        request.destinationGeo.longitude !in -180.0..180.0 -> "Invalid destination longitude."
        request.radiusMiles < 1.0 || request.radiusMiles > 200.0 -> "Search radius must be between 1 and 200 miles."
        request.endDate.isBefore(request.startDate) -> "End date must be on or after start date."
        else -> null
    }

    private object QuotaExceededSignal : Throwable(null, null, false, false)

    private companion object {
        const val TAG = "ExternalEventDiscovery"
        /** Comfortably above the 50-candidate search cap so an area with many pre-existing published events can't push a just-published candidate off the readback page before it's found. */
        const val RECONCILE_QUERY_LIMIT = 150
    }
}
