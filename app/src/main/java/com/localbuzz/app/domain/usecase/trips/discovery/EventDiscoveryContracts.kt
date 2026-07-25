package com.localbuzz.app.domain.usecase.trips.discovery

import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import java.time.Instant
import java.time.LocalDate

/**
 * Domain-layer contracts for Gemini-powered external event discovery
 * (`GEMINI_EVENT_DISCOVERY.md`). Mirrors `functions/src/contracts/eventDiscovery/eventDiscoveryContracts.ts`
 * field-for-field — this is the Android side of the same wire contract, not
 * a redesign of it.
 *
 * Deliberately separate from Trips Core's own, simpler
 * [com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryRequest]/
 * `Result`/`Candidate` (`TripGeminiContracts.kt`) — that shape has no
 * categories/filters/quota/pagination, matching the scope Trips Core
 * actually shipped against (a placeholder `NOT_CONFIGURED` service). This
 * chunk's own multi-screen flow (setup -> filters -> results -> detail)
 * needs the richer shape below; [GeminiExternalEventDiscoveryService] is
 * the adapter that lets Trips Core's existing, already-wired call site
 * benefit from a real backend too, without either shape needing to change.
 */

enum class EventDiscoveryResultStatus { OK, PARTIAL, EMPTY, SERVICE_NOT_CONFIGURED, UNKNOWN }

enum class EventDiscoveryVerificationStatus { SOURCE_CONFIRMED, PARTIAL_INFORMATION, LOW_CONFIDENCE, UNKNOWN }

enum class EventDiscoveryCostType { FREE, FIXED, RANGE, UNKNOWN }

data class EventDiscoverySearchRequest(
    val tripId: String,
    val destinationLabel: String,
    val destinationGeo: GeoLocation,
    val destinationTimezone: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val categories: List<EventCategory> = emptyList(),
    val freeOnly: Boolean = false,
    val familyFriendly: Boolean = false,
    val radiusMiles: Double = 25.0,
    /** Opaque cursor into a previously-returned, still-cached result page — never a client-constructed query. */
    val cacheCursor: String? = null,
)

data class EventDiscoveryQuotaState(
    val used: Int,
    val limit: Int,
    val remaining: Int,
    val resetDate: LocalDate,
)

/**
 * One validated, source-backed candidate. Never treated as business/admin
 * verified (`APP_SPEC.md` §6.5) — [verificationStatus] only ever describes
 * how well-attested the *source material* is, and saving this to a trip
 * always produces a [com.localbuzz.app.domain.model.TripItem] with
 * `verificationStatus = UNVERIFIED` regardless (server-enforced).
 */
data class DiscoveredEventCandidate(
    val candidateId: String,
    val title: String,
    val description: String?,
    val category: EventCategory?,
    val organizerName: String?,
    val venueName: String?,
    /** A single display-formatted address line, not a structured [com.localbuzz.app.domain.model.Address] — Gemini extraction doesn't reliably split city/state/zip. */
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val startAt: Instant,
    val endAt: Instant?,
    val timezone: String?,
    val costType: EventDiscoveryCostType?,
    val minimumCost: Double?,
    val maximumCost: Double?,
    val currency: String?,
    val displayCost: String?,
    val ticketUrl: String?,
    val sourceUrl: String,
    val sourceName: String,
    val sourceRetrievedAt: Instant,
    /** 0.0-1.0. */
    val confidence: Double,
    val verificationStatus: EventDiscoveryVerificationStatus,
    val familyFriendly: Boolean?,
    val ageRestriction: String?,
)

data class EventDiscoverySearchResult(
    val status: EventDiscoveryResultStatus,
    val candidates: List<DiscoveredEventCandidate>,
    /** User-facing explanation when [status] isn't [EventDiscoveryResultStatus.OK] — never fabricated data standing in for a real result. */
    val message: String?,
    val quota: EventDiscoveryQuotaState,
    val fromCache: Boolean,
    val nextCacheCursor: String?,
)
