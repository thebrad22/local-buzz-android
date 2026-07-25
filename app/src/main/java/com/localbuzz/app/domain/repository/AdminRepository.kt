package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessVerificationRequest
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.usecase.admin.AdminAuditLogEntry
import com.localbuzz.app.domain.usecase.admin.AdminContentEntityType
import com.localbuzz.app.domain.usecase.admin.AdminDashboardCounters
import com.localbuzz.app.domain.usecase.admin.ContentModerationAction
import com.localbuzz.app.domain.usecase.admin.FeaturableEntityType
import com.localbuzz.app.domain.usecase.admin.ModerationQueueItem
import com.localbuzz.app.domain.usecase.admin.OperationalMetrics
import com.localbuzz.app.domain.usecase.admin.ReportResolutionAction
import com.localbuzz.app.domain.usecase.admin.VerificationReviewDecision

/**
 * Everything the admin section reads/writes. Read-list methods query
 * Firestore directly (already permitted for a signed-in admin/moderator by
 * `firestore.rules`' `isAdmin()`/`isModerator()` read rules on
 * `businessVerificationRequests`/`reports`/`moderationQueue`/
 * `adminAuditLogs` — no callable needed for reads). Every *mutation*
 * instead calls the matching `functions/src/functions/admin/` callable —
 * required (not just preferred) for `adminAuditLogs`/`moderationQueue`
 * writes and for `users/{uid}.accountStatus` (no client-writable path
 * exists for either, see `ADMIN_OPERATIONS.md`).
 *
 * **Not functional against the deployed backend today**: this project runs
 * on the Firebase Spark plan, which cannot host Cloud Functions at all —
 * every mutation method here will fail with an `UNAVAILABLE`/not-found
 * error until the project upgrades to Blaze and a future chunk adds the
 * `functions/src/index.ts` export lines (see
 * `feature/admin/INTEGRATION_REQUIREMENTS.md`). Unlike
 * `EngagementRepository`'s fire-and-forget calls, these are NOT treated as
 * non-fatal — an admin action failing must surface a real error to the
 * admin, since silently no-op'ing a suspend/remove/approve action would be
 * actively misleading.
 */
interface AdminRepository {
    suspend fun isCurrentUserAdmin(forceRefresh: Boolean = false): Boolean
    suspend fun isCurrentUserModerator(forceRefresh: Boolean = false): Boolean
    fun currentUserUid(): String?

    suspend fun getDashboardCounters(): DomainResult<AdminDashboardCounters>
    suspend fun getOperationalMetrics(days: Int? = null): DomainResult<OperationalMetrics>

    suspend fun listPendingVerificationRequests(limit: Int = 50): DomainResult<List<BusinessVerificationRequest>>
    suspend fun getVerificationRequest(requestId: String): DomainResult<BusinessVerificationRequest>

    /**
     * Calls the business-management chunk's existing
     * `reviewVerificationRequest` callable, then best-effort records an
     * `adminAuditLogs` entry via `recordAdminAuditLog` — that callable
     * doesn't write its own audit record (a documented cross-chunk gap,
     * see `feature/admin/FEATURE_STATUS.md`), so this is a two-step,
     * non-atomic sequence rather than one transactional call. If the audit
     * step fails after the review itself already succeeded, the review is
     * NOT rolled back — the underlying action already happened and reverting
     * it would be its own separate, audited action.
     */
    suspend fun reviewBusinessVerification(
        requestId: String,
        decision: VerificationReviewDecision,
        reviewReason: String?,
    ): DomainResult<Unit>

    suspend fun listOpenReports(limit: Int = 50): DomainResult<List<Report>>
    suspend fun getReport(reportId: String): DomainResult<Report>
    suspend fun resolveReport(
        reportId: String,
        action: ReportResolutionAction,
        note: String? = null,
        duplicateOfReportId: String? = null,
        confirmSelfSuspension: Boolean? = null,
    ): DomainResult<Unit>

    suspend fun listModerationQueue(limit: Int = 50): DomainResult<List<ModerationQueueItem>>
    suspend fun getModerationQueueItem(itemId: String): DomainResult<ModerationQueueItem>
    suspend fun moderateContent(
        entityType: AdminContentEntityType,
        entityId: String,
        channelId: String? = null,
        action: ContentModerationAction,
        reason: String? = null,
    ): DomainResult<Unit>

    suspend fun listSuspendedUsers(limit: Int = 50): DomainResult<List<UserAccount>>
    suspend fun getUser(uid: String): DomainResult<UserAccount>
    suspend fun suspendAccount(
        targetUid: String,
        reason: String,
        expiresAt: String? = null,
        note: String? = null,
        confirmSelfSuspension: Boolean? = null,
    ): DomainResult<Unit>
    suspend fun reactivateAccount(targetUid: String, note: String? = null): DomainResult<Unit>

    suspend fun setContentFeatured(entityType: FeaturableEntityType, entityId: String, featured: Boolean): DomainResult<Unit>

    suspend fun listAuditLog(limit: Int = 50): DomainResult<List<AdminAuditLogEntry>>

    suspend fun recordAdminAuditLog(
        actionType: String,
        entityType: String,
        entityId: String,
        beforeSummary: String? = null,
        afterSummary: String? = null,
        reason: String? = null,
    ): DomainResult<Unit>

    suspend fun updateAppConfig(values: Map<String, Any>): DomainResult<Map<String, Any>>
}
