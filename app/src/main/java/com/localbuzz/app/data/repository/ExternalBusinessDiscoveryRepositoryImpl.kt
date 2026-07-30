package com.localbuzz.app.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.core.location.Geohash
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryCandidateValidator
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryQuotaClient
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryRegisteredExclusion
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.BusinessExtractionProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GroundedBusinessSearchProvider
import com.localbuzz.app.data.mapper.toDomainError
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchResult
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessHours
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Calls Gemini **directly from the app** instead of the never-deployed
 * `discoverExternalBusinesses` Cloud Function (this Firebase project stays
 * on the free Spark plan; deploying any Cloud Function requires the paid
 * Blaze plan, which the user chose not to enable). The Gemini Developer API
 * itself is billed completely separately from Firebase and has its own free
 * tier, so this trades away the old design's one hard rule
 * (`ExternalBusinessDiscoveryRepository`'s doc comment: "never a direct
 * client call to any search/Gemini API") for a shippable feature — the
 * accepted trade-off is that the Gemini key ships inside the APK (mitigate,
 * don't eliminate, by restricting the key to this app's package name +
 * signing certificate in Google Cloud Console) and quota enforcement becomes
 * soft/client-side (`BusinessDiscoveryQuotaClient`'s doc comment) rather than
 * server-trusted.
 *
 * Orchestrates the exact same pipeline order as
 * `discoverExternalBusinessesHandler` in
 * `functions/src/functions/gemini/discoverExternalBusinesses.ts`: validate
 * -> resolve quota -> grounded search -> structured extraction -> validate
 * candidates -> exclude already-registered businesses -> build result. Two
 * simplifications vs. the server version, both safe because the Android UI
 * never actually exercises them (`BusinessDiscoveryViewModel`/`BusinessDiscoveryUiState`
 * have no references to `fromCache`/`nextCacheCursor`): no shared
 * cross-user cache (a Firestore cache would need `externalBusinessSearchCache`'s
 * currently server-only rules opened up, for a benefit that matters far less
 * once quota is per-user anyway) and no pagination (a single search already
 * returns every validated candidate, capped at 50 same as the server).
 */
class ExternalBusinessDiscoveryRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val authLazy: Lazy<FirebaseAuth>,
    private val dispatcherProvider: DispatcherProvider,
    private val searchProvider: GroundedBusinessSearchProvider,
    private val extractionProvider: BusinessExtractionProvider,
    private val candidateValidator: BusinessDiscoveryCandidateValidator,
    private val registeredExclusion: BusinessDiscoveryRegisteredExclusion,
    private val quotaClient: BusinessDiscoveryQuotaClient,
    private val businessRepository: BusinessRepository,
    private val geocodingRepository: GeocodingRepository,
    private val eventDiscoveryRepository: ExternalEventDiscoveryRepositoryImpl,
) : ExternalBusinessDiscoveryRepository {

    override suspend fun searchBusinesses(request: BusinessDiscoverySearchRequest): DomainResult<BusinessDiscoverySearchResult> {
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

    /** Same order as `discoverExternalBusinessesHandler` in `discoverExternalBusinesses.ts`: (cache check omitted, see class doc) -> service-configured check -> quota peek/consume -> grounded search -> extraction -> validation -> registered-business exclusion -> build result. */
    private suspend fun orchestrate(uid: String, request: BusinessDiscoverySearchRequest): BusinessDiscoverySearchResult {
        if (!searchProvider.isConfigured) {
            return BusinessDiscoverySearchResult(
                status = BusinessDiscoveryResultStatus.SERVICE_NOT_CONFIGURED,
                candidates = emptyList(),
                message = "External business search isn't set up yet.",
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

        val rawBusinesses = extractionProvider.extract(grounded, request)
        val validated = candidateValidator.validate(rawBusinesses, request)
        val finalCandidates = registeredExclusion.exclude(
            validated.candidates,
            request.destinationGeo.latitude,
            request.destinationGeo.longitude,
            request.radiusMiles,
        )
        val rejectedCount = validated.rejectedCount + (validated.candidates.size - finalCandidates.size)

        publishDiscoveredBusinesses(uid, finalCandidates, request)
        triggerEventDiscovery(request)

        val reconciledCandidates = reconcileWithFirestore(finalCandidates, request)

        val status = when {
            reconciledCandidates.isEmpty() -> BusinessDiscoveryResultStatus.EMPTY
            rejectedCount > 0 || reconciledCandidates.size < finalCandidates.size -> BusinessDiscoveryResultStatus.PARTIAL
            else -> BusinessDiscoveryResultStatus.OK
        }
        val message = when (status) {
            BusinessDiscoveryResultStatus.EMPTY ->
                if (rawBusinesses.isNotEmpty()) {
                    "Search found information, but nothing could be verified as a real, unregistered business."
                } else {
                    "No businesses were found for this search."
                }
            BusinessDiscoveryResultStatus.PARTIAL -> "Some results couldn't be fully verified, or were already on LocalBuzz, and were excluded."
            else -> null
        }

        return BusinessDiscoverySearchResult(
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
     * response as the results screen's source of truth -- every candidate
     * shown here is confirmed to exist as a real Firestore document right
     * now (a [publishDiscoveredBusinesses] failure for a given candidate
     * silently drops it here too), ordered the same nearest-first way
     * Home/Explore already order this same data. Falls back to the
     * unreconciled [candidates] if the readback query itself fails, so a
     * transient Firestore read error doesn't wipe out an otherwise-
     * successful search.
     */
    private suspend fun reconcileWithFirestore(
        candidates: List<DiscoveredBusinessCandidate>,
        request: BusinessDiscoverySearchRequest,
    ): List<DiscoveredBusinessCandidate> {
        if (candidates.isEmpty()) return candidates
        val readback = runCatching {
            businessRepository.queryActiveBusinessesNear(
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

        val byNormalizedName = candidates.associateBy { it.name.trim().lowercase() }
        return nearby.mapNotNull { byNormalizedName[it.item.normalizedName] }
    }

    private fun emptyResult(quota: BusinessDiscoveryQuotaState) = BusinessDiscoverySearchResult(
        status = BusinessDiscoveryResultStatus.EMPTY,
        candidates = emptyList(),
        message = "No businesses were found for this search.",
        quota = quota,
        fromCache = false,
        nextCacheCursor = null,
    )

    /** Mirrors `DiscoverExternalBusinessesRequestSchema`'s bounds; `null` means valid. */
    private fun validateRequest(request: BusinessDiscoverySearchRequest): String? = when {
        request.destinationLabel.isBlank() || request.destinationLabel.length > 200 -> "Destination is required."
        request.destinationGeo.latitude !in -90.0..90.0 -> "Invalid destination latitude."
        request.destinationGeo.longitude !in -180.0..180.0 -> "Invalid destination longitude."
        request.radiusMiles < 1.0 || request.radiusMiles > 200.0 -> "Search radius must be between 1 and 200 miles."
        else -> null
    }

    /**
     * Auto-publishes each validated candidate as a live, `active` Business
     * doc (see `businessDiscoveryCreateMap`'s doc comment) so it shows up in
     * Home/Explore immediately, without a separate claim step. Best-effort:
     * one candidate failing to write (name collision, transient Firestore
     * error, ...) never fails the search itself -- the user still sees their
     * search results either way. Requires coordinates, since the
     * geohash-indexed feed query needs one -- Gemini's extraction almost
     * never returns raw lat/long (it only reports facts explicitly present
     * in the source text, which is normally a street address, not GPS
     * coordinates), so this forward-geocodes [DiscoveredBusinessCandidate.address]
     * via the same [GeocodingRepository] the registration wizard uses, and
     * skips candidates that have neither.
     */
    private suspend fun publishDiscoveredBusinesses(
        uid: String,
        candidates: List<DiscoveredBusinessCandidate>,
        request: BusinessDiscoverySearchRequest,
    ) {
        candidates.forEach { candidate ->
            val located = resolveLocation(candidate, request)
            if (located == null) {
                Log.w(TAG, "publishDiscoveredBusinesses: skipping '${candidate.name}' -- no coordinates and geocoding found none")
                return@forEach
            }

            val normalizedName = candidate.name.trim().lowercase()
            val slug = normalizedName.replace(Regex("[^a-z0-9]+"), "-").trim('-')
            // createDiscoveredBusiness never throws -- Firestore failures surface as
            // DomainResult.Failure (see firestoreCall), not a thrown exception.
            when (
                val result = runCatching {
                    businessRepository.createDiscoveredBusiness(
                        ownerUid = uid,
                        name = candidate.name,
                        normalizedName = normalizedName,
                        slug = slug,
                        category = candidate.category ?: "other",
                        description = candidate.description,
                        email = candidate.email,
                        phone = candidate.phone,
                        websiteUrl = candidate.websiteUrl,
                        geo = located.geo,
                        geohash = located.geohash,
                        city = located.city,
                        state = located.state,
                        country = located.country,
                        sourceUrl = candidate.sourceUrl,
                        sourceName = candidate.sourceName,
                        confidence = candidate.confidence,
                        hours = toBusinessHours(candidate.hours),
                    )
                }.onFailure { Log.e(TAG, "publishDiscoveredBusinesses: threw for '${candidate.name}'", it) }.getOrNull()
            ) {
                is DomainResult.Success -> Log.d(TAG, "publishDiscoveredBusinesses: published '${candidate.name}' as ${result.value}")
                is DomainResult.Failure -> Log.e(TAG, "publishDiscoveredBusinesses: failed for '${candidate.name}' -- ${result.error}")
                null -> Unit
            }
        }
    }

    /**
     * Gemini's source text states hours in local wall-clock time with no
     * reliable timezone signal of its own -- the device's own zone is the
     * same lossy stand-in [com.localbuzz.app.domain.usecase.trips.discovery.GeminiExternalEventDiscoveryService]
     * already documents for its own timezone gap. `null` when the candidate
     * has no hours at all, so a business with no source-stated hours simply
     * has none published, not a fabricated all-closed week.
     */
    private fun toBusinessHours(hours: DiscoveredBusinessHours?): BusinessHours? {
        if (hours == null || hours.weekly.isEmpty()) return null
        return BusinessHours(
            timezone = ZoneId.systemDefault().id,
            weekly = hours.weekly.mapValues { (_, day) ->
                DayHours(closed = day.closed, intervals = day.intervals.map { OpeningInterval(it.opensAt, it.closesAt) })
            },
        )
    }

    /**
     * "Discover businesses" also discovers/auto-publishes local events for
     * the same destination -- one user action, two Gemini searches (against
     * separate, independent daily quotas, so exhausting one never blocks the
     * other). Best-effort: [ExternalEventDiscoveryRepositoryImpl.searchEvents]
     * already never throws (wraps everything in [DomainResult]), so a
     * failure/quota-exceeded here is just logged, never surfaced to the
     * business search's own caller/UI.
     */
    private suspend fun triggerEventDiscovery(request: BusinessDiscoverySearchRequest) {
        val today = LocalDate.now()
        val eventRequest = EventDiscoverySearchRequest(
            tripId = "",
            destinationLabel = request.destinationLabel,
            destinationGeo = request.destinationGeo,
            destinationTimezone = "UTC",
            startDate = today,
            endDate = today.plusDays(EVENT_SEARCH_WINDOW_DAYS),
            radiusMiles = request.radiusMiles,
        )
        val result = runCatching { eventDiscoveryRepository.searchEvents(eventRequest) }
            .onFailure { Log.e(TAG, "triggerEventDiscovery: threw", it) }
            .getOrNull()
        if (result is DomainResult.Failure) {
            Log.w(TAG, "triggerEventDiscovery: failed -- ${result.error}")
        }
    }

    private data class ResolvedLocation(val geo: GeoLocation, val geohash: String, val city: String?, val state: String?, val country: String?)

    /** Prefers Gemini's own coordinates when present (rare); otherwise
     * forward-geocodes the candidate's address text, qualified with the
     * search destination so a bare street name doesn't geocode somewhere
     * else entirely. `null` when there's no address to geocode or the
     * geocoder finds nothing. */
    private suspend fun resolveLocation(candidate: DiscoveredBusinessCandidate, request: BusinessDiscoverySearchRequest): ResolvedLocation? {
        val latitude = candidate.latitude
        val longitude = candidate.longitude
        if (latitude != null && longitude != null) {
            return ResolvedLocation(GeoLocation(latitude, longitude), Geohash.encode(latitude, longitude), null, null, null)
        }

        val address = candidate.address?.takeIf { it.isNotBlank() } ?: return null
        val query = "$address, ${request.destinationLabel}"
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

    /** Internal control-flow signal only -- never surfaced as a real error; caught in [searchBusinesses] and mapped to [DomainError.QuotaExceeded]. */
    private object QuotaExceededSignal : Throwable(null, null, false, false)

    private companion object {
        const val TAG = "ExternalBusinessDiscovery"
        const val EVENT_SEARCH_WINDOW_DAYS = 30L
        /** Comfortably above the 50-candidate search cap so an area with many pre-existing active businesses can't push a just-published candidate off the readback page before it's found. */
        const val RECONCILE_QUERY_LIMIT = 150
    }
}
