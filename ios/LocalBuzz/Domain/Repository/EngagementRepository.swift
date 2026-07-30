import Foundation

/// Fire-and-forget client for the `recordEngagement` Cloud Function
/// (`ENGAGEMENT_ANALYTICS.md`). **Not deployed in this environment** — the
/// project is on the Firebase Spark plan, which cannot host Cloud Functions
/// (same situation as Android's `EngagementRepository`). Every call site
/// treats a failure as non-fatal: it never blocks the user-visible action it
/// accompanies. Mirrors Android's `EngagementRepository`.
protocol EngagementRepository {
    func recordEngagement(
        entityType: SavedItemEntityType,
        entityId: String,
        actionType: EngagementActionType,
        businessId: String?,
        idempotencyKey: String?
    ) async -> DomainResult<Void>
}

extension EngagementRepository {
    func recordEngagement(
        entityType: SavedItemEntityType,
        entityId: String,
        actionType: EngagementActionType
    ) async -> DomainResult<Void> {
        await recordEngagement(
            entityType: entityType, entityId: entityId, actionType: actionType,
            businessId: nil, idempotencyKey: nil
        )
    }
}
