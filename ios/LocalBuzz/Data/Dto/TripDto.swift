import FirebaseFirestore
import Foundation

/// `Codable` mirror of `trips/{tripId}`. Mirrors Android's `TripDto`.
struct TripDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var id: String?
    var schemaVersion: Int = TripDto.currentSchemaVersion
    var ownerUid: String = ""
    var name: String = ""
    var destinationLabel: String?
    var destinationGeo: GeoPoint?
    var destinationGeohash: String?
    var destinationCity: String?
    var destinationState: String?
    var destinationCountry: String?
    var timezone: String?
    // ISO local dates (yyyy-MM-dd) — date-only, no time-of-day or zone.
    var startDate: String = ""
    var endDate: String = ""
    var interests: [String] = []
    var travelerType: String?
    var budget: String?
    var pace: String = "balanced"
    var transportMode: String = "mixed"
    var status: String = "active"
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
}
