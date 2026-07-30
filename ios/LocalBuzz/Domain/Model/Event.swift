import Foundation

/// Mirrors Android's `EventCategory`. `Hashable` added in Chunk 10b
/// (discovery UI) — needed for `Set<EventCategory>`/`ForEach(id: \.self)`
/// use, which requires a real `Hashable` conformance rather than the
/// `RawRepresentable`-provided `==` operator alone.
enum EventCategory: String, Codable, CaseIterable, Hashable {
    case food, liveMusic = "live_music", nightlife, sports, family, outdoors
    case artsCulture = "arts_culture", shopping, community, festival, wellness, travel, other, unknown

    static func fromValue(_ value: String?) -> EventCategory {
        EventCategory(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `CostType`.
enum CostType: String, Codable {
    case free, fixed, range, unknown

    static func fromValue(_ value: String?) -> CostType {
        CostType(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `Cost`.
struct Cost {
    let type: CostType
    var minAmount: Double?
    var maxAmount: Double?
    var currency: String?
    var displayLabel: String?
}

/// Mirrors Android's `SourceType`.
enum SourceType: String, Codable {
    case business, admin, external
    case userSubmitted = "user_submitted"
    case unknown

    static func fromValue(_ value: String?) -> SourceType {
        SourceType(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `EventVerificationStatus`.
enum EventVerificationStatus: String, Codable {
    case businessVerified = "business_verified"
    case adminVerified = "admin_verified"
    case sourceBacked = "source_backed"
    case unverified, rejected, unknown

    static func fromValue(_ value: String?) -> EventVerificationStatus {
        EventVerificationStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `EventStatus`.
enum EventStatus: String, Codable {
    case draft, published, cancelled, expired, unpublished, removed, unknown

    static func fromValue(_ value: String?) -> EventStatus {
        EventStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// `events/{eventId}`. `sourceType`/`sourceUrl`/`sourceName`/
/// `sourceRetrievedAt`/`sourceConfidence` are server-controlled for
/// externally-sourced events — an owner can never edit them or mark an
/// external event as verified. `sponsored` and `popularityScore` are always
/// server-controlled (SECURITY.md). Mirrors Android's `Event`.
struct Event: Identifiable {
    let id: String
    let schemaVersion: Int
    let ownerUid: String?
    let businessId: String?
    let organizerName: String?
    let title: String
    let normalizedTitle: String
    let description: String?
    let category: EventCategory
    let imageUrl: String?
    let venueName: String?
    let address: Address?
    let geo: GeoLocation?
    let geohash: String?
    let city: String?
    let state: String?
    let country: String?
    let timezone: String?
    let startAt: Date
    let endAt: Date?
    let recurrence: String?
    let cost: Cost?
    let ticketUrl: String?
    let familyFriendly: Bool?
    let ageRestriction: String?
    let capacity: Int?
    let sourceType: SourceType
    let sourceUrl: String?
    let sourceName: String?
    let sourceRetrievedAt: Date?
    let sourceConfidence: Double?
    let verificationStatus: EventVerificationStatus
    let status: EventStatus
    let sponsored: Bool
    let popularityScore: Double
    let createdAt: Date?
    let updatedAt: Date?
    let publishedAt: Date?
    let cancelledAt: Date?

    static let maxTitleLength = 150
    static let maxDescriptionLength = 5000
    static let approvedUrlSchemes: Set<String> = ["http", "https"]
}
