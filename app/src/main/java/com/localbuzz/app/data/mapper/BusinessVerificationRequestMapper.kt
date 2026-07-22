package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.BusinessVerificationRequestDto
import com.localbuzz.app.domain.model.BusinessVerificationRequest
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationRequestStatus

fun BusinessVerificationRequestDto.toDomain(): BusinessVerificationRequest = BusinessVerificationRequest(
    id = id,
    schemaVersion = schemaVersion,
    businessId = businessId,
    requesterUid = requesterUid,
    method = BusinessVerificationRequestMethod.fromValue(method),
    businessEmail = businessEmail,
    businessPhone = businessPhone,
    evidenceStoragePath = evidenceStoragePath,
    notes = notes,
    status = BusinessVerificationRequestStatus.fromValue(status),
    reviewerUid = reviewerUid,
    reviewReason = reviewReason,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    reviewedAt = reviewedAt?.toInstant(),
)

/** Review fields (reviewerUid/reviewReason/status transitions) are never included — server/admin-only (SECURITY.md). */
fun businessVerificationRequestCreateMap(
    businessId: String,
    requesterUid: String,
    method: BusinessVerificationRequestMethod,
    businessEmail: String?,
    businessPhone: String?,
    evidenceStoragePath: String?,
    notes: String?,
): Map<String, Any?> {
    require((notes?.length ?: 0) <= BusinessVerificationRequest.MAX_NOTES_LENGTH) {
        "notes must be at most ${BusinessVerificationRequest.MAX_NOTES_LENGTH} characters"
    }
    return mapOf(
        "schemaVersion" to BusinessVerificationRequestDto.CURRENT_SCHEMA_VERSION,
        "businessId" to businessId,
        "requesterUid" to requesterUid,
        "method" to method.value,
        "businessEmail" to businessEmail,
        "businessPhone" to businessPhone,
        "evidenceStoragePath" to evidenceStoragePath,
        "notes" to notes,
        "status" to BusinessVerificationRequestStatus.PENDING.value,
        "reviewerUid" to null,
        "reviewReason" to null,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "reviewedAt" to null,
    )
}
