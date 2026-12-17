import Foundation

/// Domain-layer contracts for Gemini-powered external business discovery.
/// Mirrors Android's `domain/usecase/businessDiscovery/BusinessDiscoveryContracts.kt`
/// field-for-field. Unlike event discovery, a search here isn't scoped to a
/// trip — there's no `tripId`.

enum BusinessDiscoveryResultStatus: Equatable { case ok, partial, empty, serviceNotConfigured, unknown }

/// Never LocalBuzz's real `BusinessVerificationStatus` values — this only ever describes how well-attested the *source material* is.
enum BusinessDiscoveryVerificationStatus: Equatable { case sourceConfirmed, partialInformation, lowConfidence, unknown }

struct BusinessDiscoverySearchRequest {
    let destinationLabel: String
    let destinationGeo: GeoLocation
    var categories: [String] = []
    var radiusMiles: Double = 25.0
    /// Opaque cursor into a previously-returned, still-cached result page — never a client-constructed query.
    var cacheCursor: String?
}

struct BusinessDiscoveryQuotaState: Equatable {
    let used: Int
    let limit: Int
    let remaining: Int
    let resetDate: CalendarDate
}

struct DiscoveredBusinessOpeningInterval: Equatable {
    let opensAt: String
    let closesAt: String
}

struct DiscoveredBusinessDayHours: Equatable {
    let closed: Bool
    var intervals: [DiscoveredBusinessOpeningInterval] = []
}

/// Keyed by lowercase weekday name (monday..sunday). A day missing from
/// `weekly` means the source never stated hours for it, not that it's
/// closed. No timezone of its own — the repository supplies the device's
/// zone when publishing (same lossy stand-in as Android).
struct DiscoveredBusinessHours: Equatable {
    let weekly: [String: DiscoveredBusinessDayHours]
}

/// One validated, source-backed candidate. Never treated as a registered,
/// verified LocalBuzz business.
struct DiscoveredBusinessCandidate: Equatable {
    let candidateId: String
    let name: String
    let description: String?
    /// A discovery-specific category string (`DiscoveryBusinessCategories.all`).
    let category: String?
    /// A single display-formatted address line, not a structured `Address`.
    let address: String?
    let latitude: Double?
    let longitude: Double?
    let phone: String?
    let email: String?
    let websiteUrl: String?
    let sourceUrl: String
    let sourceName: String
    let sourceRetrievedAt: Date
    /// 0.0-1.0.
    let confidence: Double
    let verificationStatus: BusinessDiscoveryVerificationStatus
    var hours: DiscoveredBusinessHours?
}

struct BusinessDiscoverySearchResult {
    let status: BusinessDiscoveryResultStatus
    let candidates: [DiscoveredBusinessCandidate]
    /// User-facing explanation when `status` isn't `.ok`.
    let message: String?
    let quota: BusinessDiscoveryQuotaState
    let fromCache: Bool
    let nextCacheCursor: String?
}

/// The discovery-specific category taxonomy (mirrors Android's
/// `DISCOVERY_BUSINESS_CATEGORIES`).
enum DiscoveryBusinessCategories {
    static let all: [String] = [
        "restaurant", "cafe", "retail", "nightlife", "service",
        "fitness", "arts_culture", "outdoors", "lodging", "other",
    ]
}
