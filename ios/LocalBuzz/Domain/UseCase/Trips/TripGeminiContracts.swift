import Foundation

/// Stable contracts for a future Gemini-powered event-discovery and
/// itinerary-optimization agent. `APP_SPEC.md` and Trips Core's own brief
/// explicitly exclude any Gemini network call from this layer — nothing
/// here makes a request. These types exist purely so a later chunk can
/// implement against a fixed shape without touching this chunk's UI,
/// navigation, or repository code, and so the deterministic "Basic
/// Optimization" flow this chunk *does* ship can produce output in the
/// exact same shape a Gemini optimizer will later produce. Mirrors
/// Android's `TripGeminiContracts.kt`.

/// A request to search for events outside LocalBuzz's own catalog, scoped
/// to a trip's destination/dates/interests.
struct ExternalEventDiscoveryRequest {
    let tripId: String
    /// `nil` — a trip created without a resolved destination has no geo to scope a search to.
    let destinationLabel: String?
    let destinationGeo: GeoLocation?
    let startDate: CalendarDate
    let endDate: CalendarDate
    /// Stable interest category IDs (`APP_SPEC.md`'s onboarding interest taxonomy), never free text.
    let interests: [String]
    var maxResults: Int = 20
}

enum ExternalEventDiscoveryStatus: Equatable {
    /// No external-search backend is wired up yet — the honest default in this chunk.
    case notConfigured
    case ok
    case partial
    case failed
}

struct ExternalEventDiscoveryResult {
    let status: ExternalEventDiscoveryStatus
    let candidates: [ExternalEventCandidate]
    /// User-facing explanation when `status` isn't `.ok` — never fabricated data standing in for a real result.
    let message: String?
}

/// One externally-discovered candidate event. Deliberately narrow, matching
/// `ExternalEventSnapshot`'s "safe to copy" field set (`APP_SPEC.md` §6.5)
/// plus the extra scheduling/location fields a `TripItem` needs.
/// `sourceUrl`/`sourceName` are required, not optional — an external
/// candidate with no attributable source should never be constructed.
/// Adding a candidate to a trip always produces a `TripItem` with
/// `sourceType = .external`, `verificationStatus = .unverified`
/// (server-enforced, `SECURITY.md`) — this contract carries no verification
/// claim of its own.
struct ExternalEventCandidate {
    let title: String
    let description: String?
    let imageUrl: String?
    let startDate: CalendarDate?
    let startTime: String?
    let venueName: String?
    let address: Address?
    let geo: GeoLocation?
    let costLabel: String?
    let sourceUrl: String
    let sourceName: String
    /// 0.0–1.0, `nil` when the discovery backend doesn't report a confidence score.
    let sourceConfidence: Double?
}

struct TripOptimizationRequest {
    let tripId: String
    let pace: TripPace
    let transportMode: TransportMode
    let items: [TripItem]
}

/// Mirrors Android's `TripOptimizationChangeType`.
enum TripOptimizationChangeType: Equatable {
    case reordered, rescheduled, dayMoved, unchanged
}

/// One proposed change to a single item within a `TripOptimizationProposal`.
/// `type` is `.reordered` for every change this chunk's deterministic Basic
/// Optimization produces (see `BasicItineraryOptimizer`) — `.rescheduled`/
/// `.dayMoved` exist for a future Gemini optimizer that may propose moving
/// an item's time or day, but Basic Optimization never alters
/// `TripItem.date`/`startTime`/`endTime`, only `sortOrder` (see
/// `TripOptimizationProposal`'s doc comment for the full list of fields no
/// optimizer may ever alter).
struct TripOptimizationChange {
    let itemId: String
    let type: TripOptimizationChangeType
    let previousDate: CalendarDate?
    let proposedDate: CalendarDate?
    let previousStartTime: String?
    let proposedStartTime: String?
    let previousSortOrder: Int
    let proposedSortOrder: Int
    let rationale: String
}

/// Mirrors Android's `TripOptimizationWarningType`.
enum TripOptimizationWarningType: Equatable {
    case unresolvedConflict, itemUnscheduled, lowConfidence
}

struct TripOptimizationWarning {
    let type: TripOptimizationWarningType
    let itemIds: [String]
    let message: String
}

/// Mirrors Android's `OptimizationSource`.
enum OptimizationSource: Equatable {
    case basic, gemini
}

/// A full proposed re-plan of a trip's itinerary — the one shape both this
/// chunk's deterministic Basic Optimization and a future Gemini optimizer
/// must produce. Never applied automatically: the caller always renders
/// this as a diff-style preview (`changes`) and requires an explicit user
/// Accept before any write reaches Firestore (`APP_SPEC.md` §4.4 —
/// "explicit Accept/Discard, never silently applied").
///
/// **Fact fields an optimizer may never alter**: `TripItem.title`,
/// `eventId`, `externalEventSnapshot`, `venueName`, `address`, `geo`,
/// `costLabel`, `sourceUrl`/`sourceName`, `verificationStatus` — these never
/// appear in any `TripOptimizationChange`. Only `date`/`startTime`/
/// `endTime`/`sortOrder` may ever be proposed as changed, and only for
/// items where `isFixed` is `false` — fixed items never appear in `changes`
/// at all.
///
/// `generatedBy` labels which engine produced the proposal so the UI can
/// render "Basic Optimization" vs. a future "Gemini Optimization" label
/// without ever presenting deterministic output as AI-generated (or vice
/// versa).
struct TripOptimizationProposal {
    let tripId: String
    let generatedBy: OptimizationSource
    let changes: [TripOptimizationChange]
    let warnings: [TripOptimizationWarning]
    let summary: String

    var isEmpty: Bool { changes.isEmpty }
}
