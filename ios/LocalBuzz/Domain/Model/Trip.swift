import Foundation

/// Mirrors Android's `TripStatus`. `Hashable` added in Chunk 9b (Trips UI) —
/// needed for `Picker`/`ForEach(id: \.self)` use, which requires a real
/// `Hashable` conformance rather than the `RawRepresentable`-provided `==`
/// alone.
enum TripStatus: String, Codable, Hashable {
    case active, completed, archived, deleted, unknown

    static func fromValue(_ value: String?) -> TripStatus { TripStatus(rawValue: value ?? "") ?? .unknown }
}

/// Mirrors Android's `TripPace`. `Hashable` added in Chunk 9b — see `TripStatus`'s note.
enum TripPace: String, Codable, Hashable {
    case relaxed, balanced, packed, unknown

    static func fromValue(_ value: String?) -> TripPace { TripPace(rawValue: value ?? "") ?? .unknown }
}

/// Mirrors Android's `TransportMode`. `Hashable` added in Chunk 9b — see `TripStatus`'s note.
enum TransportMode: String, Codable, Hashable {
    case walking, driving, transit, mixed, unknown

    static func fromValue(_ value: String?) -> TransportMode { TransportMode(rawValue: value ?? "") ?? .unknown }
}

/// `trips/{tripId}` — owner-only. `startDate`/`endDate` are date-only (no
/// time-of-day), per `DATA_MODEL.md`'s timestamp conventions. Mirrors
/// Android's `Trip`.
struct Trip: Identifiable {
    let id: String
    let schemaVersion: Int
    let ownerUid: String
    let name: String
    let destinationLabel: String?
    let destinationGeo: GeoLocation?
    let destinationGeohash: String?
    let destinationCity: String?
    let destinationState: String?
    let destinationCountry: String?
    let timezone: String?
    let startDate: CalendarDate
    let endDate: CalendarDate
    let interests: [String]
    let travelerType: String?
    let budget: String?
    let pace: TripPace
    let transportMode: TransportMode
    let status: TripStatus
    let createdAt: Date?
    let updatedAt: Date?

    static let maxNameLength = 100
    static let maxInterests = 20
}
