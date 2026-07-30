import FirebaseFirestore
import Foundation

/// `Codable` mirror of `specials/{specialId}`. Mirrors Android's `SpecialDto`.
struct SpecialDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var id: String?
    var schemaVersion: Int = SpecialDto.currentSchemaVersion
    var ownerUid: String = ""
    var businessId: String = ""
    var title: String = ""
    var normalizedTitle: String = ""
    var description: String?
    var imageUrl: String?
    var originalPrice: Double?
    var offerPrice: Double?
    var currency: String?
    var couponCode: String?
    var terms: String?
    var startsAt: Timestamp?
    var expiresAt: Timestamp?
    var redemptionUrl: String?
    var redemptionInstructions: String?
    var inStore: Bool = true
    var online: Bool = false
    var quantityCap: Int?
    var address: AddressDto?
    var geo: GeoPoint?
    var geohash: String?
    var city: String?
    var state: String?
    var country: String?
    var timezone: String?
    var status: String = "draft"
    var sponsored: Bool = false
    var popularityScore: Double = 0.0
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
    var publishedAt: Timestamp?
}
