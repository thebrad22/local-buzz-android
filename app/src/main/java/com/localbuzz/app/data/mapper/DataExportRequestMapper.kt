package com.localbuzz.app.data.mapper

import com.localbuzz.app.data.dto.DataExportRequestDto
import com.localbuzz.app.domain.model.DataExportRequest
import com.localbuzz.app.domain.model.DataExportStatus

fun DataExportRequestDto.toDomain(): DataExportRequest = DataExportRequest(
    id = id,
    uid = uid,
    schemaVersion = schemaVersion,
    status = DataExportStatus.fromValue(status),
    downloadUrl = downloadUrl,
    failureReason = failureReason,
    requestedAt = requestedAt?.toInstant(),
    processedAt = processedAt?.toInstant(),
    expiresAt = expiresAt?.toInstant(),
)
