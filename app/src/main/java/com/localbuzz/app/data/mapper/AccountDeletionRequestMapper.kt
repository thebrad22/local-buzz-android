package com.localbuzz.app.data.mapper

import com.localbuzz.app.data.dto.AccountDeletionRequestDto
import com.localbuzz.app.data.dto.BusinessDispositionDto
import com.localbuzz.app.domain.model.AccountDeletionRequest
import com.localbuzz.app.domain.model.AccountDeletionStatus
import com.localbuzz.app.domain.model.BusinessDisposition
import com.localbuzz.app.domain.model.BusinessDispositionChoice

fun BusinessDispositionDto.toDomain(): BusinessDisposition? {
    val choice = BusinessDispositionChoice.fromValue(choice) ?: return null
    return BusinessDisposition(businessId = businessId, choice = choice, transferToUid = transferToUid)
}

fun BusinessDisposition.toWriteMap(): Map<String, Any?> = mapOf(
    "businessId" to businessId,
    "choice" to choice.value,
    "transferToUid" to transferToUid,
)

fun AccountDeletionRequestDto.toDomain(): AccountDeletionRequest = AccountDeletionRequest(
    id = id,
    uid = uid,
    schemaVersion = schemaVersion,
    status = AccountDeletionStatus.fromValue(status),
    businessDispositions = businessDispositions.mapNotNull { it.toDomain() },
    acknowledgedSubscriptionWarning = acknowledgedSubscriptionWarning,
    failureReason = failureReason,
    requestedAt = requestedAt?.toInstant(),
    processedAt = processedAt?.toInstant(),
)
