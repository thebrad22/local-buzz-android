package com.localbuzz.app.domain.usecase.businessDiscovery

import com.localbuzz.app.domain.model.GeoLocation
import java.time.Instant

/**
 * Domain-layer contracts for Gemini-powered external business discovery.
 * Mirrors `functions/src/contracts/businessDiscovery/businessDiscoveryContracts.ts`
 * field-for-field — this is the Android side of the same wire contract, not
 * a redesign of it. Structurally the business-discovery counterpart to
 * `domain/usecase/trips/discovery/EventDiscoveryContracts.kt`.
 *
 * Unlike event discovery, a search here isn't scoped to a trip — there's no
 * `tripId` field, since a discovered business isn't attached to any trip.
 */

enum class BusinessDiscoveryResultStatus { OK, PARTIAL, EMPTY, SERVICE_NOT_CONFIGURED, UNKNOWN }

/** Never LocalBuzz's real [com.localbuzz.app.domain.model.BusinessVerificationStatus] values — this only ever describes how well-attested the *source material* is, never a LocalBuzz verification claim. */
enum class BusinessDiscoveryVerificationStatus { SOURCE_CONFIRMED, PARTIAL_INFORMATION, LOW_CONFIDENCE, UNKNOWN }

data class BusinessDiscoverySearchRequest(
    val destinationLabel: String,
    val destinationGeo: GeoLocation,
    val categories: List<String> = emptyList(),
    val radiusMiles: Double = 25.0,
    /** Opaque cursor into a previously-returned, still-cached result page — never a client-constructed query. */
    val cacheCursor: String? = null,
)

data class BusinessDiscoveryQuotaState(
    val used: Int,
    val limit: Int,
    val remaining: Int,
    val resetDate: java.time.LocalDate,
)

data class DiscoveredBusinessOpeningInterval(val opensAt: String, val closesAt: String)

data class DiscoveredBusinessDayHours(val closed: Boolean, val intervals: List<DiscoveredBusinessOpeningInterval> = emptyList())

/**
 * Keyed by lowercase weekday name (monday..sunday), same convention as
 * [com.localbuzz.app.domain.model.BusinessHours.weekly] — a day missing from
 * [weekly] means the source text simply never stated hours for it, not that
 * it's closed. Deliberately has no
 * [com.localbuzz.app.domain.model.BusinessHours.timezone] of its own: the
 * grounded source text states hours in local wall-clock time with no
 * reliable timezone signal, so [com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl]
 * supplies the device's own zone when publishing — the same lossy stand-in
 * [com.localbuzz.app.domain.usecase.trips.discovery.GeminiExternalEventDiscoveryService]
 * already documents for its own timezone gap.
 */
data class DiscoveredBusinessHours(val weekly: Map<String, DiscoveredBusinessDayHours>)

/**
 * One validated, source-backed candidate. Never treated as a registered,
 * verified LocalBuzz business — [verificationStatus] only ever describes how
 * well-attested the *source material* is. Claiming this into a real business
 * registration (`RegisterBusinessScreen`) only ever prefills the wizard's
 * fields; the resulting business still starts `unverified`/`draft` like any
 * other registration.
 */
data class DiscoveredBusinessCandidate(
    val candidateId: String,
    val name: String,
    val description: String?,
    /** A discovery-specific category string (`functions`'s `BUSINESS_DISCOVERY_CATEGORIES`) — not [com.localbuzz.app.core.model.Category], since a registered [com.localbuzz.app.domain.model.Business.category] is itself just a free-text string. */
    val category: String?,
    /** A single display-formatted address line, not a structured [com.localbuzz.app.domain.model.Address] — Gemini extraction doesn't reliably split city/state/zip. */
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String?,
    val email: String?,
    val websiteUrl: String?,
    val sourceUrl: String,
    val sourceName: String,
    val sourceRetrievedAt: Instant,
    /** 0.0-1.0. */
    val confidence: Double,
    val verificationStatus: BusinessDiscoveryVerificationStatus,
    val hours: DiscoveredBusinessHours? = null,
)

data class BusinessDiscoverySearchResult(
    val status: BusinessDiscoveryResultStatus,
    val candidates: List<DiscoveredBusinessCandidate>,
    /** User-facing explanation when [status] isn't [BusinessDiscoveryResultStatus.OK] — never fabricated data standing in for a real result. */
    val message: String?,
    val quota: BusinessDiscoveryQuotaState,
    val fromCache: Boolean,
    val nextCacheCursor: String?,
)
