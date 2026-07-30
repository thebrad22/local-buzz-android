import FirebaseFirestore
import Foundation

/// Mirrors Android's `CostDto`.
struct CostDto: Codable {
    var type: String = "unknown"
    var minAmount: Double?
    var maxAmount: Double?
    var currency: String?
    var displayLabel: String?
}

/// `Codable` mirror of `events/{eventId}`. Mirrors Android's `EventDto`.
struct EventDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var id: String?
    var schemaVersion: Int = EventDto.currentSchemaVersion
    var ownerUid: String?
    var businessId: String?
    var organizerName: String?
    var title: String = ""
    var normalizedTitle: String = ""
    var description: String?
    var category: String = "other"
    var imageUrl: String?
    var venueName: String?
    var address: AddressDto?
    var geo: GeoPoint?
    var geohash: String?
    var city: String?
    var state: String?
    var country: String?
    var timezone: String?
    var startAt: Timestamp?
    var endAt: Timestamp?
    var recurrence: String?
    var cost: CostDto?
    var ticketUrl: String?
    var familyFriendly: Bool?
    var ageRestriction: String?
    var capacity: Int?
    var sourceType: String = "business"
    var sourceUrl: String?
    var sourceName: String?
    var sourceRetrievedAt: Timestamp?
    var sourceConfidence: Double?
    var verificationStatus: String = "unverified"
    var status: String = "draft"
    var sponsored: Bool = false
    var popularityScore: Double = 0.0
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
    var publishedAt: Timestamp?
    var cancelledAt: Timestamp?
}
