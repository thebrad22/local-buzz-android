package com.localbuzz.app.data.datasource.businessdiscovery

import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.RawExtractedBusiness
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryVerificationStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import java.time.Instant
import javax.inject.Inject

data class CandidateValidationOutcome(
    val candidates: List<DiscoveredBusinessCandidate>,
    val rejectedCount: Int,
)

/**
 * Turns Gemini's raw, untrusted extraction output into the validated
 * [DiscoveredBusinessCandidate] shape the UI ever sees — a direct,
 * pure/dependency-free (no Firestore, no network) port of
 * `functions/src/services/businessDiscovery/candidateValidation.ts`, so
 * every rule stays independently unit-testable without an emulator. Dropping
 * candidates that duplicate an already-registered LocalBuzz business happens
 * in a separate step ([BusinessDiscoveryRegisteredExclusion]), since that
 * requires a Firestore read.
 */
class BusinessDiscoveryCandidateValidator @Inject constructor() {

    fun validate(
        rawBusinesses: List<RawExtractedBusiness>,
        request: BusinessDiscoverySearchRequest,
        now: Instant = Instant.now(),
    ): CandidateValidationOutcome {
        val seen = HashSet<String>()
        val candidates = ArrayList<DiscoveredBusinessCandidate>()
        var rejectedCount = 0

        rawBusinesses.forEachIndexed { index, raw ->
            if (raw.sourceUrl.isBlank() || !isValidUrl(raw.sourceUrl)) {
                rejectedCount += 1
                return@forEachIndexed
            }
            if (raw.sourceName.isBlank()) {
                rejectedCount += 1
                return@forEachIndexed
            }
            if (raw.name.isBlank()) {
                rejectedCount += 1
                return@forEachIndexed
            }
            if (raw.permanentlyClosed == true) {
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
            val websiteUrl = raw.websiteUrl?.takeIf { isValidUrl(it) }

            val key = dedupeKey(raw)
            if (!seen.add(key)) {
                rejectedCount += 1
                return@forEachIndexed
            }

            candidates.add(
                DiscoveredBusinessCandidate(
                    candidateId = buildCandidateId(index, raw),
                    name = raw.name,
                    description = raw.description,
                    category = raw.category,
                    address = raw.address,
                    latitude = raw.latitude,
                    longitude = raw.longitude,
                    phone = raw.phone,
                    email = raw.email,
                    websiteUrl = websiteUrl,
                    sourceUrl = raw.sourceUrl,
                    sourceName = raw.sourceName,
                    sourceRetrievedAt = now,
                    confidence = raw.confidence,
                    verificationStatus = deriveVerificationStatus(raw),
                    hours = raw.hours,
                ),
            )
        }

        // Optional category filter the model isn't trusted to have already applied perfectly -- re-checked here.
        val filtered = if (request.categories.isEmpty()) {
            candidates
        } else {
            candidates.filter { it.category == null || it.category in request.categories }
        }
        rejectedCount += candidates.size - filtered.size

        return CandidateValidationOutcome(candidates = filtered.take(MAX_CANDIDATES), rejectedCount = rejectedCount)
    }

    private companion object {
        val APPROVED_URL_SCHEMES = setOf("http", "https")
        const val LOW_CONFIDENCE_THRESHOLD = 0.4
        const val CONFIRMED_CONFIDENCE_THRESHOLD = 0.7
        /** A discovered business whose coordinates land further than this from the requested destination is treated as geographically implausible (likely a different city Gemini confused) rather than trusted at face value. */
        const val MAX_PLAUSIBLE_DISTANCE_MILES = 150.0
        const val MAX_CANDIDATES = 50

        fun isValidUrl(raw: String): Boolean = runCatching {
            val parsed = java.net.URI(raw)
            parsed.scheme?.lowercase() in APPROVED_URL_SCHEMES && parsed.host != null
        }.getOrDefault(false)

        fun normalizeForDedup(value: String?): String =
            (value ?: "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

        fun dedupeKey(raw: RawExtractedBusiness): String =
            "${normalizeForDedup(raw.name)}|${normalizeForDedup(raw.address)}"

        fun deriveVerificationStatus(raw: RawExtractedBusiness): BusinessDiscoveryVerificationStatus {
            if (raw.confidence < LOW_CONFIDENCE_THRESHOLD) return BusinessDiscoveryVerificationStatus.LOW_CONFIDENCE
            val hasCoreFacts = raw.address != null || (raw.latitude != null && raw.longitude != null)
            if (raw.confidence >= CONFIRMED_CONFIDENCE_THRESHOLD && hasCoreFacts) return BusinessDiscoveryVerificationStatus.SOURCE_CONFIRMED
            return BusinessDiscoveryVerificationStatus.PARTIAL_INFORMATION
        }

        /** A short, stable-within-one-response id -- never a database key, just enough for the client to reference "Detail"/"Claim" against this exact response. Same rolling-hash shape as `candidateValidation.ts`'s `buildCandidateId`. */
        fun buildCandidateId(index: Int, raw: RawExtractedBusiness): String {
            val basis = "${normalizeForDedup(raw.name)}:${normalizeForDedup(raw.address)}"
            var hash = 0
            for (char in basis) {
                hash = hash * 31 + char.code
            }
            return "cand_${index}_${hash.toUInt().toString(36)}"
        }
    }
}
