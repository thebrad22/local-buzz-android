import FirebaseFirestore
import Foundation

/// `Codable` mirror of `entitlements/{uid}`. Mirrors Android's `EntitlementDto`.
struct EntitlementDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var uid: String?
    var schemaVersion: Int = EntitlementDto.currentSchemaVersion
    var revenueCatAppUserId: String?
    var activeEntitlements: [String] = []
    var productIds: [String] = []
    var purchaseSource: String?
    var latestEventType: String?
    var expirationDates: [String: Timestamp] = [:]
    var willRenew: Bool = false
    var billingIssueDetectedAt: Timestamp?
    var lastSyncedAt: Timestamp?
}
