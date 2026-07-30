package com.localbuzz.app.data.datasource.eventdiscovery

import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.data.datasource.eventdiscovery.gemini.RawExtractedEvent
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryCostType
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryVerificationStatus
import java.time.Instant
import javax.inject.Inject

data class EventCandidateValidationOutcome(
    val candidates: List<DiscoveredEventCandidate>,
    val rejectedCount: Int,
)

/**
 * Turns Gemini's raw, untrusted event extraction output into the validated
 * [DiscoveredEventCandidate] shape the UI/auto-publish step ever sees --
 * direct port of [com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryCandidateValidator]'s
 * rule shape, adapted for events (title/startAt instead of name/address,
 * event categories instead of business categories).
 */
class EventDiscoveryCandidateValidator @Inject constructor() {

    fun validate(
        rawEvents: List<RawExtractedEvent>,
        request: EventDiscoverySearchRequest,
        now: Instant = Instant.now(),
    ): EventCandidateValidationOutcome {
        val seen = HashSet<String>()
        val candidates = ArrayList<DiscoveredEventCandidate>()
        var rejectedCount = 0

        rawEvents.forEachIndexed { index, raw ->
            if (raw.sourceUrl.isBlank() || !isValidUrl(raw.sourceUrl)) {
                rejectedCount += 1
                return@forEachIndexed
            }
            if (raw.sourceName.isBlank() || raw.title.isBlank()) {
                rejectedCount += 1
                return@forEachIndexed
            }
            if (raw.endAt != null && !raw.endAt.isAfter(raw.startAt)) {
                rejectedCount += 1
                return@forEachIndexed
            }
            if (raw.latitude != null && raw.longitude != null) {
                val destGeo = request.destinationGeo
                val distance = GeoDistance.haversineDistanceMiles(destGeo.latitude, destGeo.longitude, raw.latitude, raw.longitude)
                if (!distance.isFinite() || distance > MAX_PLAUSIBLE_DISTANCE_MILES) {
                    rejectedCount += 1
                    return@forEachIndexed
                }
            }
            val ticketUrl = raw.ticketUrl?.takeIf { isValidUrl(it) }
            val category = EventCategory.entries.firstOrNull { it.value == raw.category }

            val key = dedupeKey(raw)
            if (!seen.add(key)) {
                rejectedCount += 1
                return@forEachIndexed
            }

            candidates.add(
                DiscoveredEventCandidate(
                    candidateId = buildCandidateId(index, raw),
                    title = raw.title,
                    description = raw.description,
                    category = category,
                    organizerName = raw.organizerName,
                    venueName = raw.venueName,
                    address = raw.address,
                    latitude = raw.latitude,
                    longitude = raw.longitude,
                    startAt = raw.startAt,
                    endAt = raw.endAt,
                    timezone = null,
                    costType = mapCostType(raw.costType),
                    minimumCost = raw.minimumCost,
                    maximumCost = raw.maximumCost,
                    currency = raw.currency,
                    displayCost = null,
                    ticketUrl = ticketUrl,
                    sourceUrl = raw.sourceUrl,
                    sourceName = raw.sourceName,
                    sourceRetrievedAt = now,
                    confidence = raw.confidence,
                    verificationStatus = deriveVerificationStatus(raw),
                    familyFriendly = null,
                    ageRestriction = null,
                ),
            )
        }

        val filtered = if (request.categories.isEmpty()) {
            candidates
        } else {
            candidates.filter { it.category == null || it.category in request.categories }
        }
        rejectedCount += candidates.size - filtered.size

        return EventCandidateValidationOutcome(candidates = filtered.take(MAX_CANDIDATES), rejectedCount = rejectedCount)
    }

    private companion object {
        val APPROVED_URL_SCHEMES = setOf("http", "https")
        const val LOW_CONFIDENCE_THRESHOLD = 0.4
        const val CONFIRMED_CONFIDENCE_THRESHOLD = 0.7
        const val MAX_PLAUSIBLE_DISTANCE_MILES = 150.0
        const val MAX_CANDIDATES = 50

        fun isValidUrl(raw: String): Boolean = runCatching {
            val parsed = java.net.URI(raw)
            parsed.scheme?.lowercase() in APPROVED_URL_SCHEMES && parsed.host != null
        }.getOrDefault(false)

        fun normalizeForDedup(value: String?): String =
            (value ?: "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

        fun dedupeKey(raw: RawExtractedEvent): String =
            "${normalizeForDedup(raw.title)}|${normalizeForDedup(raw.venueName)}|${raw.startAt}"

        fun mapCostType(value: String?): EventDiscoveryCostType? = when (value) {
            "free" -> EventDiscoveryCostType.FREE
            "fixed" -> EventDiscoveryCostType.FIXED
            "range" -> EventDiscoveryCostType.RANGE
            "unknown" -> EventDiscoveryCostType.UNKNOWN
            else -> null
        }

        fun deriveVerificationStatus(raw: RawExtractedEvent): EventDiscoveryVerificationStatus {
            if (raw.confidence < LOW_CONFIDENCE_THRESHOLD) return EventDiscoveryVerificationStatus.LOW_CONFIDENCE
            val hasCoreFacts = raw.venueName != null || raw.address != null
            if (raw.confidence >= CONFIRMED_CONFIDENCE_THRESHOLD && hasCoreFacts) return EventDiscoveryVerificationStatus.SOURCE_CONFIRMED
            return EventDiscoveryVerificationStatus.PARTIAL_INFORMATION
        }

        fun buildCandidateId(index: Int, raw: RawExtractedEvent): String {
            val basis = "${normalizeForDedup(raw.title)}:${normalizeForDedup(raw.venueName)}:${raw.startAt}"
            var hash = 0
            for (char in basis) {
                hash = hash * 31 + char.code
            }
            return "cand_${index}_${hash.toUInt().toString(36)}"
        }
    }
}
