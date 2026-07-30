import Foundation

/// Domain-layer contracts for Gemini-powered external event discovery
/// (`GEMINI_EVENT_DISCOVERY.md`). Mirrors Android's `EventDiscoveryContracts.kt`
/// field-for-field.
///
/// Deliberately separate from Trips Core's own, simpler
/// `ExternalEventDiscoveryRequest`/`Result`/`Candidate` (`TripGeminiContracts.swift`)
/// — that shape has no categories/filters/quota/pagination, matching the
/// scope Trips Core actually shipped against (a placeholder `.notConfigured`
/// service). This chunk's richer shape is what `ExternalEventDiscoveryRepository`
/// uses directly; `GeminiExternalEventDiscoveryService` is the adapter that
/// lets Trips Core's existing, already-wired contract benefit from a real
/// backend too, without either shape needing to change.

enum EventDiscoveryResultStatus: Equatable {
    case ok, partial, empty, serviceNotConfigured, unknown
}

enum EventDiscoveryVerificationStatus: Equatable {
    case sourceConfirmed, partialInformation, lowConfidence, unknown
}

enum EventDiscoveryCostType: Equatable {
    case free, fixed, range, unknown
}

struct EventDiscoverySearchRequest {
    let tripId: String
    let destinationLabel: String
    let destinationGeo: GeoLocation
    let destinationTimezone: String
    let startDate: CalendarDate
    let endDate: CalendarDate
    var categories: [EventCategory] = []
    var freeOnly: Bool = false
    var familyFriendly: Bool = false
    var radiusMiles: Double = 25.0
    /// Opaque cursor into a previously-returned, still-cached result page — never a client-constructed query.
    var cacheCursor: String? = nil
}

struct EventDiscoveryQuotaState: Equatable {
    let used: Int
    let limit: Int
    let remaining: Int
    let resetDate: CalendarDate
}

/// One validated, source-backed candidate. Never treated as business/admin
/// verified (`APP_SPEC.md` §6.5) — `verificationStatus` only ever describes
/// how well-attested the *source material* is, and saving this to a trip
/// always produces a `TripItem` with `verificationStatus = .unverified`
/// regardless (server-enforced).
struct DiscoveredEventCandidate: Equatable {
    let candidateId: String
    let title: String
    let description: String?
    let category: EventCategory?
    let organizerName: String?
    let venueName: String?
    /// A single display-formatted address line, not a structured `Address` — Gemini extraction doesn't reliably split city/state/zip.
    let address: String?
    let latitude: Double?
    let longitude: Double?
    let startAt: Date
    let endAt: Date?
    let timezone: String?
    let costType: EventDiscoveryCostType?
    let minimumCost: Double?
    let maximumCost: Double?
    let currency: String?
    let displayCost: String?
    let ticketUrl: String?
    let sourceUrl: String
    let sourceName: String
    let sourceRetrievedAt: Date
    /// 0.0-1.0.
    let confidence: Double
    let verificationStatus: EventDiscoveryVerificationStatus
    let familyFriendly: Bool?
    let ageRestriction: String?
}

struct EventDiscoverySearchResult: Equatable {
    let status: EventDiscoveryResultStatus
    let candidates: [DiscoveredEventCandidate]
    /// User-facing explanation when `status` isn't `.ok` — never fabricated data standing in for a real result.
    let message: String?
    let quota: EventDiscoveryQuotaState
    let fromCache: Bool
    let nextCacheCursor: String?
}
