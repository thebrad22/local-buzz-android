package com.localbuzz.app.feature.admin

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.domain.model.BusinessVerificationRequest
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationRequestStatus
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.ReportStatus
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.model.UserRole
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.domain.usecase.admin.AdminAuditLogEntry
import com.localbuzz.app.domain.usecase.admin.AdminContentEntityType
import com.localbuzz.app.domain.usecase.admin.AdminDashboardCounters
import com.localbuzz.app.domain.usecase.admin.ContentModerationAction
import com.localbuzz.app.domain.usecase.admin.FeaturableEntityType
import com.localbuzz.app.domain.usecase.admin.ModerationQueueEntityType
import com.localbuzz.app.domain.usecase.admin.ModerationQueueItem
import com.localbuzz.app.domain.usecase.admin.ModerationQueueStatus
import com.localbuzz.app.domain.usecase.admin.OperationalMetrics
import com.localbuzz.app.domain.usecase.admin.ReportResolutionAction
import com.localbuzz.app.domain.usecase.admin.VerificationReviewDecision

fun testVerificationRequest(
    id: String = "req-1",
    businessId: String = "biz-1",
    status: BusinessVerificationRequestStatus = BusinessVerificationRequestStatus.PENDING,
) = BusinessVerificationRequest(
    id = id, schemaVersion = 1, businessId = businessId, requesterUid = "owner-1",
    method = BusinessVerificationRequestMethod.DOMAIN_EMAIL, businessEmail = "biz@example.com", businessPhone = null,
    evidenceStoragePath = null, notes = null, status = status, reviewerUid = null, reviewReason = null,
    createdAt = null, updatedAt = null, reviewedAt = null,
)

fun testReport(
    id: String = "report-1",
    entityType: ReportEntityType = ReportEntityType.EVENT,
    entityId: String = "entity-1",
    status: ReportStatus = ReportStatus.PENDING,
) = Report(
    id = id, schemaVersion = 1, reporterUid = "reporter-1", entityType = entityType, entityId = entityId,
    reason = "Spam", details = null, status = status, assignedModeratorUid = null, resolution = null,
    createdAt = null, updatedAt = null, resolvedAt = null,
)

fun testUserAccount(uid: String = "user-1", accountStatus: AccountStatus = AccountStatus.ACTIVE) = UserAccount(
    uid = uid, schemaVersion = 1, email = "$uid@example.com", displayName = "Test User", photoUrl = null,
    roles = setOf(UserRole.USER), onboardingComplete = true, accountStatus = accountStatus, isBusinessOwner = false,
    createdAt = null, updatedAt = null, lastActiveAt = null,
)

open class FakeAdminRepository : AdminRepository {
    var isAdmin: Boolean = true
    var isModerator: Boolean = true
    var currentUid: String? = "admin-1"

    var dashboardResult: DomainResult<AdminDashboardCounters> = DomainResult.Success(
        AdminDashboardCounters(0, 0, 0, 0, 0, false, null),
    )
    var operationalMetricsResult: DomainResult<OperationalMetrics> = DomainResult.Success(
        OperationalMetrics(7, 0, 0, 0, 0, 0, 0, 0, 0, null, null, null),
    )
    var pendingVerificationsResult: DomainResult<List<BusinessVerificationRequest>> = DomainResult.Success(emptyList())
    var verificationRequestResult: DomainResult<BusinessVerificationRequest> = DomainResult.Success(testVerificationRequest())
    var reviewBusinessVerificationResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var lastReviewDecision: VerificationReviewDecision? = null

    var openReportsResult: DomainResult<List<Report>> = DomainResult.Success(emptyList())
    var reportResult: DomainResult<Report> = DomainResult.Success(testReport())
    var resolveReportResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var lastResolveReportAction: ReportResolutionAction? = null
    var lastResolveReportConfirmSelfSuspension: Boolean? = null

    var moderationQueueResult: DomainResult<List<ModerationQueueItem>> = DomainResult.Success(emptyList())
    var moderationQueueItemResult: DomainResult<ModerationQueueItem> = DomainResult.Success(
        ModerationQueueItem("item-1", ModerationQueueEntityType.BUZZ_MESSAGE, "msg-1", "chan-1", "spam", "automated", ModerationQueueStatus.PENDING, null, null),
    )
    var moderateContentResult: DomainResult<Unit> = DomainResult.Success(Unit)

    var suspendedUsersResult: DomainResult<List<UserAccount>> = DomainResult.Success(emptyList())
    var userResult: DomainResult<UserAccount> = DomainResult.Success(testUserAccount())
    var suspendAccountResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var lastSuspendConfirmSelfSuspension: Boolean? = null
    var reactivateAccountResult: DomainResult<Unit> = DomainResult.Success(Unit)

    var setContentFeaturedResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var auditLogResult: DomainResult<List<AdminAuditLogEntry>> = DomainResult.Success(emptyList())
    var recordAuditLogResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updateAppConfigResult: DomainResult<Map<String, Any>> = DomainResult.Success(emptyMap())

    override suspend fun isCurrentUserAdmin(forceRefresh: Boolean): Boolean = isAdmin
    override suspend fun isCurrentUserModerator(forceRefresh: Boolean): Boolean = isModerator
    override fun currentUserUid(): String? = currentUid

    override suspend fun getDashboardCounters(): DomainResult<AdminDashboardCounters> = dashboardResult
    override suspend fun getOperationalMetrics(days: Int?): DomainResult<OperationalMetrics> = operationalMetricsResult

    override suspend fun listPendingVerificationRequests(limit: Int): DomainResult<List<BusinessVerificationRequest>> = pendingVerificationsResult
    override suspend fun getVerificationRequest(requestId: String): DomainResult<BusinessVerificationRequest> = verificationRequestResult
    override suspend fun reviewBusinessVerification(
        requestId: String,
        decision: VerificationReviewDecision,
        reviewReason: String?,
    ): DomainResult<Unit> {
        lastReviewDecision = decision
        return reviewBusinessVerificationResult
    }

    override suspend fun listOpenReports(limit: Int): DomainResult<List<Report>> = openReportsResult
    override suspend fun getReport(reportId: String): DomainResult<Report> = reportResult
    override suspend fun resolveReport(
        reportId: String,
        action: ReportResolutionAction,
        note: String?,
        duplicateOfReportId: String?,
        confirmSelfSuspension: Boolean?,
    ): DomainResult<Unit> {
        lastResolveReportAction = action
        lastResolveReportConfirmSelfSuspension = confirmSelfSuspension
        return resolveReportResult
    }

    override suspend fun listModerationQueue(limit: Int): DomainResult<List<ModerationQueueItem>> = moderationQueueResult
    override suspend fun getModerationQueueItem(itemId: String): DomainResult<ModerationQueueItem> = moderationQueueItemResult
    override suspend fun moderateContent(
        entityType: AdminContentEntityType,
        entityId: String,
        channelId: String?,
        action: ContentModerationAction,
        reason: String?,
    ): DomainResult<Unit> = moderateContentResult

    override suspend fun listSuspendedUsers(limit: Int): DomainResult<List<UserAccount>> = suspendedUsersResult
    override suspend fun getUser(uid: String): DomainResult<UserAccount> = userResult
    override suspend fun suspendAccount(
        targetUid: String,
        reason: String,
        expiresAt: String?,
        note: String?,
        confirmSelfSuspension: Boolean?,
    ): DomainResult<Unit> {
        lastSuspendConfirmSelfSuspension = confirmSelfSuspension
        return suspendAccountResult
    }

    override suspend fun reactivateAccount(targetUid: String, note: String?): DomainResult<Unit> = reactivateAccountResult

    override suspend fun setContentFeatured(entityType: FeaturableEntityType, entityId: String, featured: Boolean): DomainResult<Unit> = setContentFeaturedResult

    override suspend fun listAuditLog(limit: Int): DomainResult<List<AdminAuditLogEntry>> = auditLogResult
    override suspend fun recordAdminAuditLog(
        actionType: String,
        entityType: String,
        entityId: String,
        beforeSummary: String?,
        afterSummary: String?,
        reason: String?,
    ): DomainResult<Unit> = recordAuditLogResult

    override suspend fun updateAppConfig(values: Map<String, Any>): DomainResult<Map<String, Any>> = updateAppConfigResult
}
