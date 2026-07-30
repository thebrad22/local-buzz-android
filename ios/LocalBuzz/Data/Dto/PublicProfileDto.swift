import FirebaseFirestore
import Foundation

/// `Codable` mirror of `publicProfiles/{uid}`. Mirrors Android's `PublicProfileDto`.
struct PublicProfileDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var uid: String?
    var schemaVersion: Int = PublicProfileDto.currentSchemaVersion
    var displayName: String?
    var photoUrl: String?
    var bio: String?
    var approximateAreaLabel: String?
    var supporterBadge: Bool = false
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
}
