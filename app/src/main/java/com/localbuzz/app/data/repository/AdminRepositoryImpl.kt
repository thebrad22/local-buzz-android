package com.localbuzz.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.admin.AdminClaimsDataSource
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.data.dto.BusinessVerificationRequestDto
import com.localbuzz.app.data.dto.ReportDto
import com.localbuzz.app.data.dto.UserAccountDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessVerificationRequest
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.UserAccount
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
import dagger.Lazy
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.tasks.await

class AdminRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val firebaseAuthLazy: Lazy<FirebaseAuth>,
    private val dispatcherProvider: DispatcherProvider,
    private val adminClaimsDataSource: AdminClaimsDataSource,
) : AdminRepository {

    override suspend fun isCurrentUserAdmin(forceRefresh: Boolean): Boolean = adminClaimsDataSource.isAdmin(forceRefresh)
    override suspend fun isCurrentUserModerator(forceRefresh: Boolean): Boolean = adminClaimsDataSource.isModerator(forceRefresh)
    override fun currentUserUid(): String? =
        if (firebaseAvailability.isConfigured) firebaseAuthLazy.get().currentUser?.uid else null

    // ---- Dashboard / metrics (read-only callables) ----

    override suspend fun getDashboardCounters(): DomainResult<AdminDashboardCounters> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val result = functionsLazy.get().getHttpsCallable("getAdminDashboard").call().await()
            @Suppress("UNCHECKED_CAST")
            val data = result.data as Map<String, Any?>
            AdminDashboardCounters(
                pendingVerificationCount = (data["pendingVerificationCount"] as? Number)?.toInt() ?: 0,
                openReportCount = (data["openReportCount"] as? Number)?.toInt() ?: 0,
                moderationQueueCount = (data["moderationQueueCount"] as? Number)?.toInt() ?: 0,
                suspendedUserCount = (data["suspendedUserCount"] as? Number)?.toInt() ?: 0,
                recentlyRemovedContentCount = (data["recentlyRemovedContentCount"] as? Number)?.toInt() ?: 0,
                maintenanceEnabled = data["maintenanceEnabled"] as? Boolean ?: false,
                generatedAt = (data["generatedAt"] as? String)?.let { runCatching { Instant.parse(it) }.getOrNull() },
            )
        }

    override suspend fun getOperationalMetrics(days: Int?): DomainResult<OperationalMetrics> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val payload = buildMap<String, Any> { days?.let { put("days", it) } }
            val result = functionsLazy.get().getHttpsCallable("getOperationalMetrics").call(payload).await()
            @Suppress("UNCHECKED_CAST")
            val data = result.data as Map<String, Any?>
            OperationalMetrics(
                windowDays = (data["windowDays"] as? Number)?.toInt() ?: 0,
                newAccounts = (data["newAccounts"] as? Number)?.toInt() ?: 0,
                publishedEvents = (data["publishedEvents"] as? Number)?.toInt() ?: 0,
                publishedSpecials = (data["publishedSpecials"] as? Number)?.toInt() ?: 0,
                activeBusinesses = (data["activeBusinesses"] as? Number)?.toInt() ?: 0,
                tripsCreated = (data["tripsCreated"] as? Number)?.toInt() ?: 0,
                buzzMessagesSent = (data["buzzMessagesSent"] as? Number)?.toInt() ?: 0,
                reportsFiled = (data["reportsFiled"] as? Number)?.toInt() ?: 0,
                verificationBacklog = (data["verificationBacklog"] as? Number)?.toInt() ?: 0,
                pushDeliveryFailureRate = (data["pushDeliveryFailureRate"] as? Number)?.toDouble(),
                functionErrorRate = (data["functionErrorRate"] as? Number)?.toDouble(),
                generatedAt = (data["generatedAt"] as? String)?.let { runCatching { Instant.parse(it) }.getOrNull() },
            )
        }

    // ---- Business verification ----

    override suspend fun listPendingVerificationRequests(limit: Int): DomainResult<List<BusinessVerificationRequest>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().collection(FirestorePaths.BUSINESS_VERIFICATION_REQUESTS)
                .whereEqualTo("status", "pending")
                .orderBy("createdAt")
                .limit(limit.toLong())
                .get().await()
                .documents.mapNotNull { it.toObject(BusinessVerificationRequestDto::class.java)?.toDomain() }
        }

    override suspend fun getVerificationRequest(requestId: String): DomainResult<BusinessVerificationRequest> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.businessVerificationRequestDoc(requestId)).get().await()
                .toObject(BusinessVerificationRequestDto::class.java)!!.toDomain()
        }

    override suspend fun reviewBusinessVerification(
        requestId: String,
        decision: VerificationReviewDecision,
        reviewReason: String?,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = buildMap<String, Any> {
            put("requestId", requestId)
            put("decision", decision.value)
            reviewReason?.let { put("reviewReason", it) }
        }
        functionsLazy.get().getHttpsCallable("reviewVerificationRequest").call(payload).await()
        runCatching {
            recordAuditLogInternal(
                actionType = "verification_reviewed",
                entityType = "business",
                entityId = requestId,
                afterSummary = "decision=${decision.value}",
                reason = reviewReason,
            )
        }
        Unit
    }

    // ---- Reports ----

    override suspend fun listOpenReports(limit: Int): DomainResult<List<Report>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().collection(FirestorePaths.REPORTS)
                .whereIn("status", listOf("pending", "in_review"))
                .orderBy("createdAt")
                .limit(limit.toLong())
                .get().await()
                .documents.mapNotNull { it.toObject(ReportDto::class.java)?.toDomain() }
        }

    override suspend fun getReport(reportId: String): DomainResult<Report> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.reportDoc(reportId)).get().await()
                .toObject(ReportDto::class.java)!!.toDomain()
        }

    override suspend fun resolveReport(
        reportId: String,
        action: ReportResolutionAction,
        note: String?,
        duplicateOfReportId: String?,
        confirmSelfSuspension: Boolean?,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = buildMap<String, Any> {
            put("reportId", reportId)
            put("action", action.value)
            note?.let { put("note", it) }
            duplicateOfReportId?.let { put("duplicateOfReportId", it) }
            confirmSelfSuspension?.let { put("confirmSelfSuspension", it) }
        }
        functionsLazy.get().getHttpsCallable("resolveReport").call(payload).await()
        Unit
    }

    // ---- Content moderation ----

    override suspend fun listModerationQueue(limit: Int): DomainResult<List<ModerationQueueItem>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().collection(FirestorePaths.MODERATION_QUEUE)
                .orderBy("createdAt")
                .limit(limit.toLong())
                .get().await()
                .documents.map { doc ->
                    ModerationQueueItem(
                        id = doc.id,
                        entityType = ModerationQueueEntityType.fromValue(doc.getString("entityType")),
                        entityId = doc.getString("entityId") ?: doc.getString("messageId").orEmpty(),
                        channelId = doc.getString("channelId"),
                        reason = doc.getString("reason") ?: doc.getString("label").orEmpty(),
                        flaggedBy = doc.getString("flaggedBy") ?: "automated",
                        status = ModerationQueueStatus.fromValue(doc.getString("status") ?: "pending"),
                        createdAt = doc.getTimestamp("createdAt")?.toInstant(),
                        updatedAt = doc.getTimestamp("updatedAt")?.toInstant(),
                    )
                }
        }

    override suspend fun getModerationQueueItem(itemId: String): DomainResult<ModerationQueueItem> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val doc = firestoreLazy.get().document("${FirestorePaths.MODERATION_QUEUE}/$itemId").get().await()
            ModerationQueueItem(
                id = doc.id,
                entityType = ModerationQueueEntityType.fromValue(doc.getString("entityType")),
                entityId = doc.getString("entityId") ?: doc.getString("messageId").orEmpty(),
                channelId = doc.getString("channelId"),
                reason = doc.getString("reason") ?: doc.getString("label").orEmpty(),
                flaggedBy = doc.getString("flaggedBy") ?: "automated",
                status = ModerationQueueStatus.fromValue(doc.getString("status") ?: "pending"),
                createdAt = doc.getTimestamp("createdAt")?.toInstant(),
                updatedAt = doc.getTimestamp("updatedAt")?.toInstant(),
            )
        }

    override suspend fun moderateContent(
        entityType: AdminContentEntityType,
        entityId: String,
        channelId: String?,
        action: ContentModerationAction,
        reason: String?,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = buildMap<String, Any> {
            put("entityType", entityType.value)
            put("entityId", entityId)
            channelId?.let { put("channelId", it) }
            put("action", action.value)
            reason?.let { put("reason", it) }
        }
        functionsLazy.get().getHttpsCallable("moderateContent").call(payload).await()
        Unit
    }

    // ---- Accounts ----

    override suspend fun listSuspendedUsers(limit: Int): DomainResult<List<UserAccount>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().collection(FirestorePaths.USERS)
                .whereEqualTo("accountStatus", "suspended")
                .limit(limit.toLong())
                .get().await()
                .documents.mapNotNull { it.toObject(UserAccountDto::class.java)?.toDomain() }
        }

    override suspend fun getUser(uid: String): DomainResult<UserAccount> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.userDoc(uid)).get().await()
                .toObject(UserAccountDto::class.java)!!.toDomain()
        }

    override suspend fun suspendAccount(
        targetUid: String,
        reason: String,
        expiresAt: String?,
        note: String?,
        confirmSelfSuspension: Boolean?,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = buildMap<String, Any> {
            put("targetUid", targetUid)
            put("reason", reason)
            expiresAt?.let { put("expiresAt", it) }
            note?.let { put("note", it) }
            confirmSelfSuspension?.let { put("confirmSelfSuspension", it) }
        }
        functionsLazy.get().getHttpsCallable("suspendAccount").call(payload).await()
        Unit
    }

    override suspend fun reactivateAccount(targetUid: String, note: String?): DomainResult<Unit> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val payload = buildMap<String, Any> {
                put("targetUid", targetUid)
                note?.let { put("note", it) }
            }
            functionsLazy.get().getHttpsCallable("reactivateAccount").call(payload).await()
            Unit
        }

    // ---- Feature/unfeature ----

    override suspend fun setContentFeatured(
        entityType: FeaturableEntityType,
        entityId: String,
        featured: Boolean,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = mapOf("entityType" to entityType.value, "entityId" to entityId)
        val functionName = if (featured) "featureContent" else "unfeatureContent"
        functionsLazy.get().getHttpsCallable(functionName).call(payload).await()
        Unit
    }

    // ---- Audit log ----

    override suspend fun listAuditLog(limit: Int): DomainResult<List<AdminAuditLogEntry>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().collection(FirestorePaths.ADMIN_AUDIT_LOGS)
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .get().await()
                .documents.map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val roles = (doc.get("actorRoles") as? List<String>).orEmpty()
                    AdminAuditLogEntry(
                        id = doc.id,
                        actorUid = doc.getString("actorUid").orEmpty(),
                        actorRoles = roles,
                        actionType = doc.getString("actionType").orEmpty(),
                        entityType = doc.getString("entityType").orEmpty(),
                        entityId = doc.getString("entityId").orEmpty(),
                        beforeSummary = doc.getString("beforeSummary"),
                        afterSummary = doc.getString("afterSummary"),
                        reason = doc.getString("reason"),
                        requestId = doc.getString("requestId"),
                        createdAt = doc.getTimestamp("createdAt")?.toInstant(),
                    )
                }
        }

    override suspend fun recordAdminAuditLog(
        actionType: String,
        entityType: String,
        entityId: String,
        beforeSummary: String?,
        afterSummary: String?,
        reason: String?,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        recordAuditLogInternal(actionType, entityType, entityId, beforeSummary, afterSummary, reason)
    }

    private suspend fun recordAuditLogInternal(
        actionType: String,
        entityType: String,
        entityId: String,
        beforeSummary: String? = null,
        afterSummary: String? = null,
        reason: String? = null,
    ) {
        val payload = buildMap<String, Any> {
            put("actionType", actionType)
            put("entityType", entityType)
            put("entityId", entityId)
            beforeSummary?.let { put("beforeSummary", it) }
            afterSummary?.let { put("afterSummary", it) }
            reason?.let { put("reason", it) }
        }
        functionsLazy.get().getHttpsCallable("recordAdminAuditLog").call(payload).await()
    }

    // ---- App config ----

    override suspend fun updateAppConfig(values: Map<String, Any>): DomainResult<Map<String, Any>> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val payload = mapOf("values" to values)
            val result = functionsLazy.get().getHttpsCallable("updateAppConfig").call(payload).await()
            @Suppress("UNCHECKED_CAST")
            (result.data as? Map<String, Any>).orEmpty()
        }
}
