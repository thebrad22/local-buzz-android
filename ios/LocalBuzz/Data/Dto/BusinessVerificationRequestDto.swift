import FirebaseFirestore
import Foundation

/// `Codable` mirror of `businessVerificationRequests/{requestId}`. Mirrors
/// Android's `BusinessVerificationRequestDto`.
struct BusinessVerificationRequestDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var id: String?
    var schemaVersion: Int = BusinessVerificationRequestDto.currentSchemaVersion
    var businessId: String = ""
    var requesterUid: String = ""
    var method: String = "manual"
    var businessEmail: String?
    var businessPhone: String?
    var evidenceStoragePath: String?
    var notes: String?
    var status: String = "pending"
    var reviewerUid: String?
    var reviewReason: String?
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
    var reviewedAt: Timestamp?
}
