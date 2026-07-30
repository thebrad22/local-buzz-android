import Foundation

/// `entitlements/{uid}` — a Firebase mirror of RevenueCat state, written only
/// by trusted backend logic (webhook-driven Cloud Function). RevenueCat
/// remains the subscription authority; this is read-only from every client,
/// including the owning user (`APP_SPEC.md` §7, `SECURITY.md`). There is no
/// client create/update map for this entity. Mirrors Android's `Entitlement`.
struct Entitlement {
    let uid: String
    let schemaVersion: Int
    let revenueCatAppUserId: String?
    let activeEntitlements: [String]
    let productIds: [String]
    let purchaseSource: String?
    let latestEventType: String?
    let expirationDates: [String: Date]
    let willRenew: Bool
    let billingIssueDetectedAt: Date?
    let lastSyncedAt: Date?
}
