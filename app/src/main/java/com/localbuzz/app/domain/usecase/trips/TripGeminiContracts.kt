package com.localbuzz.app.domain.usecase.trips

import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripPace
import java.time.LocalDate

/**
 * Stable contracts for a future Gemini-powered event-discovery and
 * itinerary-optimization agent. `APP_SPEC.md` and this chunk's own brief
 * explicitly exclude any Gemini network call from Trips Core — nothing here
 * makes a request. These types exist purely so a later chunk can implement
 * against a fixed shape without touching this chunk's UI, navigation, or
 * repository code, and so the deterministic "Basic Optimization" flow this
 * chunk *does* ship can produce output in the exact same shape a Gemini
 * optimizer will later produce.
 *
 * These are placed under `domain/usecase/trips/` (Trips Core's own owned
 * package) rather than `domain/model/`, which this chunk's file-ownership
 * boundary doesn't grant write access to — a future integration pass may
 * promote them if a Gemini chunk needs to reference them from outside
 * Trips.
 */

/** A request to search for events outside LocalBuzz's own catalog, scoped to a trip's destination/dates/interests. */
data class ExternalEventDiscoveryRequest(
    val tripId: String,
    /** Nullable — a trip created without a resolved destination has no geo to scope a search to. */
    val destinationLabel: String?,
    val destinationGeo: GeoLocation?,
    val startDate: LocalDate,
    val endDate: LocalDate,
    /** Stable interest category IDs (`APP_SPEC.md`'s onboarding interest taxonomy), never free text. */
    val interests: List<String>,
    val maxResults: Int = 20,
)

enum class ExternalEventDiscoveryStatus {
    /** No external-search backend is wired up yet — the honest default in this chunk. */
    NOT_CONFIGURED,
    OK,
    PARTIAL,
    FAILED,
}

data class ExternalEventDiscoveryResult(
    val status: ExternalEventDiscoveryStatus,
    val candidates: List<ExternalEventCandidate>,
    /** User-facing explanation when [status] isn't [ExternalEventDiscoveryStatus.OK] — never fabricated data standing in for a real result. */
    val message: String?,
)

/**
 * One externally-discovered candidate event. Deliberately narrow, matching
 * [com.localbuzz.app.domain.model.ExternalEventSnapshot]'s "safe to copy"
 * field set (`APP_SPEC.md` §6.5) plus the extra scheduling/location fields a
 * [TripItem] needs. [sourceUrl]/[sourceName] are required, not nullable —
 * an external candidate with no attributable source should never be
 * constructed. Adding a candidate to a trip always produces a
 * [TripItem] with `sourceType = EXTERNAL`, `verificationStatus = UNVERIFIED`
 * (server-enforced, `SECURITY.md`) — this contract carries no verification
 * claim of its own.
 */
data class ExternalEventCandidate(
    val title: String,
    val description: String?,
    val imageUrl: String?,
    val startDate: LocalDate?,
    val startTime: String?,
    val venueName: String?,
    val address: Address?,
    val geo: GeoLocation?,
    val costLabel: String?,
    val sourceUrl: String,
    val sourceName: String,
    /** 0.0–1.0, nullable when the discovery backend doesn't report a confidence score. */
    val sourceConfidence: Double?,
)

data class TripOptimizationRequest(
    val tripId: String,
    val pace: TripPace,
    val transportMode: TransportMode,
    val items: List<TripItem>,
)

enum class TripOptimizationChangeType { REORDERED, RESCHEDULED, DAY_MOVED, UNCHANGED }

/**
 * One proposed change to a single item within a [TripOptimizationProposal].
 * [type] is [TripOptimizationChangeType.REORDERED] for every change this
 * chunk's deterministic Basic Optimization produces (see
 * `BasicItineraryOptimizer`) — `RESCHEDULED`/`DAY_MOVED` exist for a future
 * Gemini optimizer that may propose moving an item's time or day, but Basic
 * Optimization never alters [TripItem.date]/[TripItem.startTime]/
 * [TripItem.endTime], only [TripItem.sortOrder] (see [TripOptimizationProposal]
 * doc comment for the full list of fields no optimizer may ever alter).
 */
data class TripOptimizationChange(
    val itemId: String,
    val type: TripOptimizationChangeType,
    val previousDate: LocalDate?,
    val proposedDate: LocalDate?,
    val previousStartTime: String?,
    val proposedStartTime: String?,
    val previousSortOrder: Int,
    val proposedSortOrder: Int,
    val rationale: String,
)

enum class TripOptimizationWarningType { UNRESOLVED_CONFLICT, ITEM_UNSCHEDULED, LOW_CONFIDENCE }

data class TripOptimizationWarning(
    val type: TripOptimizationWarningType,
    val itemIds: List<String>,
    val message: String,
)

enum class OptimizationSource { BASIC, GEMINI }

/**
 * A full proposed re-plan of a trip's itinerary — the one shape both this
 * chunk's deterministic Basic Optimization and a future Gemini optimizer
 * must produce. Never applied automatically: the caller always renders this
 * as a diff-style preview (`changes`) and requires an explicit user Accept
 * before any write reaches Firestore (`APP_SPEC.md` §4.4 — "explicit
 * Accept/Discard, never silently applied").
 *
 * **Fact fields an optimizer may never alter**: [TripItem.title],
 * [TripItem.eventId], [TripItem.externalEventSnapshot], [TripItem.venueName],
 * [TripItem.address], [TripItem.geo], [TripItem.costLabel],
 * [TripItem.sourceUrl]/[TripItem.sourceName], [TripItem.verificationStatus] —
 * these never appear in any [TripOptimizationChange]. Only
 * [TripItem.date]/[TripItem.startTime]/[TripItem.endTime]/[TripItem.sortOrder]
 * may ever be proposed as changed, and only for items where
 * [TripItem.isFixed] is `false` — fixed items never appear in [changes] at all.
 *
 * [generatedBy] labels which engine produced the proposal so the UI can
 * render "Basic Optimization" vs. a future "Gemini Optimization" label
 * without ever presenting deterministic output as AI-generated (or vice versa).
 */
data class TripOptimizationProposal(
    val tripId: String,
    val generatedBy: OptimizationSource,
    val changes: List<TripOptimizationChange>,
    val warnings: List<TripOptimizationWarning>,
    val summary: String,
) {
    val isEmpty: Boolean get() = changes.isEmpty()
}
