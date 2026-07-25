package com.localbuzz.app.domain.usecase.trips.discovery

import com.localbuzz.app.data.repository.ExternalEventDiscoveryRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.usecase.trips.ExternalEventCandidate
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryRequest
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryResult
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryService
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryStatus
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * The real [ExternalEventDiscoveryService] implementation Trips Core's own
 * `feature/trips/INTEGRATION_REQUIREMENTS.md` (§8, "Future Gemini chunk —
 * what it needs from Trips Core") asked for — a drop-in replacement for
 * `NotConfiguredExternalEventDiscoveryService`, backed by this chunk's real
 * [ExternalEventDiscoveryRepository]/`discoverExternalEvents` callable.
 *
 * Adapts between Trips Core's simpler, non-paginated, non-quota-aware
 * contract (`TripGeminiContracts.kt`) and this chunk's richer
 * [EventDiscoverySearchRequest]/[EventDiscoverySearchResult] (categories,
 * filters, quota, pagination) that `feature/trips/discovery/`'s own
 * multi-screen flow uses directly. Two fields are always lossy in this
 * direction, deliberately rather than by omission:
 * - [ExternalEventCandidate.imageUrl] is always `null` — this
 *   chunk's discovery pipeline never extracts an image, so there is
 *   nothing honest to put there.
 * - [ExternalEventCandidate.address] is always `null` — a
 *   discovered candidate only ever carries a single free-text address
 *   line ([DiscoveredEventCandidate.address]), and splitting that into
 *   [com.localbuzz.app.domain.model.Address]'s structured
 *   line1/city/state/postalCode/country fields would mean guessing at a
 *   split point, which is exactly the kind of invented-fact this feature's
 *   factuality rules forbid.
 *
 * Not wired in anywhere yet — `AddEventViewModel` still constructor-injects
 * `NotConfiguredExternalEventDiscoveryService` directly (Trips Core
 * couldn't add a Hilt `@Binds`, and neither can this chunk: `di/` is
 * outside both chunks' file ownership). See
 * `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` for the exact
 * two-line change a future integration pass needs to make.
 */
class GeminiExternalEventDiscoveryService @Inject constructor(
    private val repository: ExternalEventDiscoveryRepository,
) : ExternalEventDiscoveryService {

    override suspend fun discover(request: ExternalEventDiscoveryRequest): ExternalEventDiscoveryResult {
        val destinationGeo = request.destinationGeo
        if (destinationGeo == null || request.destinationLabel.isNullOrBlank()) {
            return ExternalEventDiscoveryResult(
                status = ExternalEventDiscoveryStatus.NOT_CONFIGURED,
                candidates = emptyList(),
                message = "Set a trip destination first to search for events.",
            )
        }

        val bridgedRequest = EventDiscoverySearchRequest(
            tripId = request.tripId,
            destinationLabel = request.destinationLabel,
            destinationGeo = destinationGeo,
            // Trips Core's own contract doesn't carry a resolved timezone (`TripGeminiContracts.kt`'s
            // `ExternalEventDiscoveryRequest` has none) -- the device's own zone is a reasonable stand-in
            // for "roughly when local events happen," never presented to the user as the destination's
            // actual timezone.
            destinationTimezone = ZoneId.systemDefault().id,
            startDate = request.startDate,
            endDate = request.endDate,
            categories = request.interests.mapNotNull { mapInterestToEventCategory(it) }.distinct(),
        )

        return when (val result = repository.searchEvents(bridgedRequest)) {
            is DomainResult.Success -> result.value.toTripGeminiResult(request.maxResults)
            is DomainResult.Failure -> ExternalEventDiscoveryResult(
                status = ExternalEventDiscoveryStatus.FAILED,
                candidates = emptyList(),
                message = "Couldn't search for events right now. Try again shortly.",
            )
        }
    }
}

private fun mapInterestToEventCategory(interestId: String): EventCategory? =
    when (InterestCategory.fromId(interestId)) {
        InterestCategory.FOOD_AND_DRINK -> EventCategory.FOOD
        InterestCategory.LIVE_MUSIC -> EventCategory.LIVE_MUSIC
        InterestCategory.NIGHTLIFE -> EventCategory.NIGHTLIFE
        InterestCategory.SPORTS -> EventCategory.SPORTS
        InterestCategory.FAMILY -> EventCategory.FAMILY
        InterestCategory.OUTDOORS -> EventCategory.OUTDOORS
        InterestCategory.ARTS_CULTURE -> EventCategory.ARTS_CULTURE
        InterestCategory.SHOPPING -> EventCategory.SHOPPING
        InterestCategory.COMMUNITY -> EventCategory.COMMUNITY
        InterestCategory.FESTIVALS -> EventCategory.FESTIVAL
        InterestCategory.WELLNESS -> EventCategory.WELLNESS
        InterestCategory.TRAVEL -> EventCategory.TRAVEL
        null -> null
    }

private fun EventDiscoverySearchResult.toTripGeminiResult(maxResults: Int): ExternalEventDiscoveryResult {
    val status = when (status) {
        EventDiscoveryResultStatus.OK, EventDiscoveryResultStatus.EMPTY -> ExternalEventDiscoveryStatus.OK
        EventDiscoveryResultStatus.PARTIAL -> ExternalEventDiscoveryStatus.PARTIAL
        EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED -> ExternalEventDiscoveryStatus.NOT_CONFIGURED
        EventDiscoveryResultStatus.UNKNOWN -> ExternalEventDiscoveryStatus.FAILED
    }
    return ExternalEventDiscoveryResult(
        status = status,
        candidates = candidates.take(maxResults).map { it.toTripGeminiCandidate() },
        message = message,
    )
}

private fun DiscoveredEventCandidate.toTripGeminiCandidate(): ExternalEventCandidate {
    val zone = timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val startZoned = startAt.atZone(zone)
    return ExternalEventCandidate(
        title = title,
        description = description,
        imageUrl = null,
        startDate = startZoned.toLocalDate(),
        startTime = startZoned.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
        venueName = venueName,
        address = null,
        geo = if (latitude != null && longitude != null) GeoLocation(latitude, longitude) else null,
        costLabel = displayCost,
        sourceUrl = sourceUrl,
        sourceName = sourceName,
        sourceConfidence = confidence,
    )
}
