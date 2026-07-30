import FirebaseFirestore
import Foundation

struct ExternalEventSnapshotDto: Codable {
    var title: String = ""
    var description: String?
    var imageUrl: String?
    var sourceUrl: String?
    var sourceName: String?
}

/// `Codable` mirror of `trips/{tripId}/items/{itemId}`. Mirrors Android's `TripItemDto`.
struct TripItemDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var id: String?
    var schemaVersion: Int = TripItemDto.currentSchemaVersion
    var type: String = "custom"
    var eventId: String?
    var externalEventSnapshot: ExternalEventSnapshotDto?
    var title: String = ""
    // ISO local date (yyyy-MM-dd) — date-only.
    var date: String?
    var startTime: String?
    var endTime: String?
    var timezone: String?
    var venueName: String?
    var address: AddressDto?
    var geo: GeoPoint?
    var costLabel: String?
    var sourceType: String = "user_submitted"
    var sourceUrl: String?
    var sourceName: String?
    var verificationStatus: String = "unverified"
    var notes: String?
    var sortOrder: Int = 0
    var isFixed: Bool = false
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
}
