import Foundation

/// Single source of truth for every Firestore collection/document path.
/// Repository implementations build references through this enum instead of
/// inlining path strings — keeps paths in sync with `firestore.rules` and
/// `firestore.indexes.json`, and with `DATA_MODEL.md`'s collection tree.
/// Mirrors Android's `FirestorePaths.kt` exactly (same collection names, same
/// document-ID scheme) so both clients address identical documents.
enum FirestorePaths {
    static let users = "users"
    static let privateSubcollection = "private"
    static let privateProfileDocName = "profile"
    static let publicProfiles = "publicProfiles"
    static let businesses = "businesses"
    static let businessVerificationRequests = "businessVerificationRequests"
    static let events = "events"
    static let specials = "specials"
    static let savedItemsSubcollection = "savedItems"
    static let buzzChannels = "buzzChannels"
    static let buzzMessagesSubcollection = "messages"
    static let trips = "trips"
    static let tripItemsSubcollection = "items"
    static let entitlements = "entitlements"
    static let reports = "reports"
    static let blocks = "blocks"
    static let blockedUsersSubcollection = "blockedUsers"
    static let notifications = "notifications"
    static let notificationItemsSubcollection = "items"
    static let fcmTokens = "fcmTokens"
    static let fcmTokenTokensSubcollection = "tokens"
    static let appConfig = "appConfig"
    static let externalSearchCache = "externalSearchCache"
    static let aiUsage = "aiUsage"
    static let aiUsageDaysSubcollection = "days"
    static let moderationQueue = "moderationQueue"
    static let analyticsDaily = "analyticsDaily"
    static let adminAuditLogs = "adminAuditLogs"
    static let feedback = "feedback"
    static let dataExportRequests = "dataExportRequests"
    static let accountDeletionRequests = "accountDeletionRequests"

    static func userDoc(_ uid: String) -> String { "\(users)/\(uid)" }
    static func privateProfileDoc(_ uid: String) -> String {
        "\(users)/\(uid)/\(privateSubcollection)/\(privateProfileDocName)"
    }
    static func publicProfileDoc(_ uid: String) -> String { "\(publicProfiles)/\(uid)" }
    static func businessDoc(_ businessId: String) -> String { "\(businesses)/\(businessId)" }
    static func businessVerificationRequestDoc(_ requestId: String) -> String {
        "\(businessVerificationRequests)/\(requestId)"
    }
    static func eventDoc(_ eventId: String) -> String { "\(events)/\(eventId)" }
    static func specialDoc(_ specialId: String) -> String { "\(specials)/\(specialId)" }
    static func savedItemDoc(_ uid: String, _ savedItemId: String) -> String {
        "\(users)/\(uid)/\(savedItemsSubcollection)/\(savedItemId)"
    }
    static func buzzChannelDoc(_ channelId: String) -> String { "\(buzzChannels)/\(channelId)" }
    static func buzzMessageDoc(_ channelId: String, _ messageId: String) -> String {
        "\(buzzChannels)/\(channelId)/\(buzzMessagesSubcollection)/\(messageId)"
    }
    static func tripDoc(_ tripId: String) -> String { "\(trips)/\(tripId)" }
    static func tripItemDoc(_ tripId: String, _ itemId: String) -> String {
        "\(trips)/\(tripId)/\(tripItemsSubcollection)/\(itemId)"
    }
    static func entitlementDoc(_ uid: String) -> String { "\(entitlements)/\(uid)" }
    static func reportDoc(_ reportId: String) -> String { "\(reports)/\(reportId)" }
    static func blockedUserDoc(_ uid: String, _ blockedUid: String) -> String {
        "\(blocks)/\(uid)/\(blockedUsersSubcollection)/\(blockedUid)"
    }
    static func notificationDoc(_ uid: String, _ notificationId: String) -> String {
        "\(notifications)/\(uid)/\(notificationItemsSubcollection)/\(notificationId)"
    }
    static func fcmTokenDoc(_ uid: String, _ tokenId: String) -> String {
        "\(fcmTokens)/\(uid)/\(fcmTokenTokensSubcollection)/\(tokenId)"
    }
    static func appConfigDoc(_ documentId: String) -> String { "\(appConfig)/\(documentId)" }

    /// Deterministic saved-item document ID — prevents duplicate saves for
    /// the same entity (see `DATA_MODEL.md`).
    static func savedItemId(_ entityType: String, _ entityId: String) -> String { "\(entityType)_\(entityId)" }
}
