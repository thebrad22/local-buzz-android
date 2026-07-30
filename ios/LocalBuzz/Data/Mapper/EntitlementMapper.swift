import FirebaseFirestore
import Foundation

/// Mirrors Android's `EntitlementMapper.kt`.
extension EntitlementDto {
    func toDomain() -> Entitlement {
        Entitlement(
            uid: uid ?? "",
            schemaVersion: schemaVersion,
            revenueCatAppUserId: revenueCatAppUserId,
            activeEntitlements: activeEntitlements,
            productIds: productIds,
            purchaseSource: purchaseSource,
            latestEventType: latestEventType,
            expirationDates: expirationDates.mapValues { $0.dateValue() },
            willRenew: willRenew,
            billingIssueDetectedAt: billingIssueDetectedAt?.dateValue(),
            lastSyncedAt: lastSyncedAt?.dateValue()
        )
    }
}
