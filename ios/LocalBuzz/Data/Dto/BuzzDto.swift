import FirebaseFirestore
import Foundation

/// Mirrors Android's `BlockDto`.
struct BlockDto: Codable {
    static let currentSchemaVersion = 1
    @DocumentID var blockedUid: String?
    var schemaVersion: Int?
    var createdAt: Date?
}

/// Mirrors Android's `BuzzChannelDto`.
struct BuzzChannelDto: Codable {
    static let currentSchemaVersion = 1
    @DocumentID var id: String?
    var schemaVersion: Int?
    var name: String?
    var locationLabel: String?
    var city: String?
    var state: String?
    var country: String?
    var center: GeoPoint?
    var geohash: String?
    var radiusMiles: Int?
    var status: String?
    var slowModeSeconds: Int?
    var minimumAccountAgeHours: Int?
    var createdAt: Date?
    var updatedAt: Date?
}

/// Mirrors Android's `BuzzMessageDto`.
struct BuzzMessageDto: Codable {
    static let currentSchemaVersion = 1
    @DocumentID var id: String?
    var schemaVersion: Int?
    var authorUid: String?
    var text: String?
    var imageUrl: String?
    var replyToMessageId: String?
    var reactionCounts: [String: Int]?
    var moderationStatus: String?
    var moderationLabels: [String]?
    var createdAt: Date?
    var editedAt: Date?
    var deletedAt: Date?
}
