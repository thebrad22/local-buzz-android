package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EngagementActionType
import com.localbuzz.app.domain.model.SavedItemEntityType

/**
 * Fire-and-forget client for the `recordEngagement` Cloud Function
 * (`ENGAGEMENT_ANALYTICS.md`) — increments a protected server-side
 * aggregate counter. **Not deployed in this environment**: this project runs
 * on the Firebase Spark plan, which cannot host Cloud Functions at all (see
 * `provisionUserProfile.ts`'s identical situation, `SECURITY.md` §1.1).
 * Every call site treats a failure here as non-fatal — never blocks the
 * user-visible action it accompanies (`DetailScreens.md` offline behavior:
 * "queued or safely dropped with logging").
 */
interface EngagementRepository {
    suspend fun recordEngagement(
        entityType: SavedItemEntityType,
        entityId: String,
        actionType: EngagementActionType,
        businessId: String? = null,
        idempotencyKey: String? = null,
    ): DomainResult<Unit>
}
