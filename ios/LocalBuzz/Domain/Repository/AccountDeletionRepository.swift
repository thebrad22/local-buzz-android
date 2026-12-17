import Foundation

enum BusinessDispositionChoice: String {
    case transfer
    case deactivate
    case requestSupportReview = "request_support_review"
}

struct BusinessDisposition: Equatable {
    let businessId: String
    let choice: BusinessDispositionChoice
    var transferToUid: String?

    var writeMap: [String: Any] {
        var map: [String: Any] = ["businessId": businessId, "choice": choice.rawValue]
        map["transferToUid"] = transferToUid ?? NSNull()
        return map
    }
}

/// Mirrors Android's `AccountDeletionRepository` minus
/// `observeLatestDeletionRequest`/`cancelDeletion` (no screen uses them yet —
/// they belong with the pending-deletion status UI).
protocol AccountDeletionRepository {
    func getOwnedBusinesses(uid: String) async -> DomainResult<[Business]>
    func requestDeletion(
        uid: String,
        businessDispositions: [BusinessDisposition],
        acknowledgedSubscriptionWarning: Bool
    ) async -> DomainResult<String>
}
