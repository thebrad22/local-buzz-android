import Foundation

/// Mirrors Android's `TripItemType`. `Hashable` added in Chunk 9b (Trips UI)
/// — needed for `ForEach(id: \.self)` use, which requires a real `Hashable`
/// conformance rather than the `RawRepresentable`-provided `==` alone.
enum TripItemType: String, Codable, Hashable {
    case localEvent = "local_event"
    case externalEvent = "external_event"
    case custom, meal, travel, lodging, unknown

    static func fromValue(_ value: String?) -> TripItemType { TripItemType(rawValue: value ?? "") ?? .unknown }
}

/// Deliberately narrow — only fields safe to copy from an external/
/// Gemini-discovered event (`APP_SPEC.md` §6.5). Mirrors Android's
/// `ExternalEventSnapshot`.
struct ExternalEventSnapshot: Equatable {
    let title: String
    let description: String?
    let imageUrl: String?
    let sourceUrl: String?
    let sourceName: String?
}

/// `trips/{tripId}/items/{itemId}` — trip-owner-only. `verificationStatus`
/// can never be client-set to a "verified" value for a `.externalEvent` item
/// (`SECURITY.md`) — that's server-only. Mirrors Android's `TripItem`.
struct TripItem: Identifiable {
    let id: String
    let tripId: String
    let schemaVersion: Int
    let type: TripItemType
    let eventId: String?
    let externalEventSnapshot: ExternalEventSnapshot?
    let title: String
    let date: CalendarDate?
    let startTime: String?
    let endTime: String?
    let timezone: String?
    let venueName: String?
    let address: Address?
    let geo: GeoLocation?
    let costLabel: String?
    let sourceType: SourceType
    let sourceUrl: String?
    let sourceName: String?
    let verificationStatus: EventVerificationStatus
    let notes: String?
    let sortOrder: Int
    let isFixed: Bool
    let createdAt: Date?
    let updatedAt: Date?

    static let maxTitleLength = 150
    static let maxNotesLength = 1000
    static let minSortOrder = 0
    static let maxSortOrder = 10_000
    static let approvedUrlSchemes: Set<String> = ["http", "https"]
}
