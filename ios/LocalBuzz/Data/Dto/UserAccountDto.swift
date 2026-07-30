import FirebaseFirestore
import Foundation

/// `Codable` mirror of `users/{uid}`. Mirrors Android's `UserAccountDto`.
struct UserAccountDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var uid: String?
    var schemaVersion: Int = UserAccountDto.currentSchemaVersion
    var email: String?
    var displayName: String?
    var photoUrl: String?
    var roles: [String] = ["user"]
    var onboardingComplete: Bool = false
    var accountStatus: String = "active"
    var isBusinessOwner: Bool = false
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
    var lastActiveAt: Timestamp?
}
