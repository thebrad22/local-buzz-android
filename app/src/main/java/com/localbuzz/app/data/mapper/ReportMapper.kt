package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.ReportDto
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.ReportStatus

fun ReportDto.toDomain(): Report = Report(
    id = id,
    schemaVersion = schemaVersion,
    reporterUid = reporterUid,
    entityType = ReportEntityType.fromValue(entityType),
    entityId = entityId,
    reason = reason,
    details = details,
    status = ReportStatus.fromValue(status),
    assignedModeratorUid = assignedModeratorUid,
    resolution = resolution,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    resolvedAt = resolvedAt?.toInstant(),
)

/** Triage fields (`assignedModeratorUid`/`resolution`/non-pending `status`) are never included — moderator/admin-only. */
fun reportCreateMap(
    reporterUid: String,
    entityType: ReportEntityType,
    entityId: String,
    reason: String,
    details: String?,
): Map<String, Any?> {
    require(entityType != ReportEntityType.UNKNOWN) { "entityType must be a recognized value" }
    require(reason.isNotBlank() && reason.length <= Report.MAX_REASON_LENGTH) {
        "reason must be 1..${Report.MAX_REASON_LENGTH} characters"
    }
    require((details?.length ?: 0) <= Report.MAX_DETAILS_LENGTH) {
        "details must be at most ${Report.MAX_DETAILS_LENGTH} characters"
    }

    return mapOf(
        "schemaVersion" to ReportDto.CURRENT_SCHEMA_VERSION,
        "reporterUid" to reporterUid,
        "entityType" to entityType.value,
        "entityId" to entityId,
        "reason" to reason,
        "details" to details,
        "status" to ReportStatus.PENDING.value,
        "assignedModeratorUid" to null,
        "resolution" to null,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "resolvedAt" to null,
    )
}
