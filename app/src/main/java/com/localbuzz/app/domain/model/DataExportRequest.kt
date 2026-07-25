package com.localbuzz.app.domain.model

import java.time.Instant

/** `dataExportRequests/{requestId}` — owner create/read, server processing (DATA_MODEL.md, APP_SPEC.md §4.6). */
enum class DataExportStatus(val value: String) {
    REQUESTED("requested"),
    PROCESSING("processing"),
    READY("ready"),
    FAILED("failed"),
    EXPIRED("expired"),
    DOWNLOADED("downloaded"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun fromValue(value: String?): DataExportStatus = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

/**
 * A user's request to export their own data. [downloadUrl]/[expiresAt] are
 * only ever populated by server-side processing once [status] reaches
 * [DataExportStatus.READY] — never client-writable (SECURITY.md).
 */
data class DataExportRequest(
    val id: String,
    val uid: String,
    val schemaVersion: Int,
    val status: DataExportStatus,
    val downloadUrl: String?,
    val failureReason: String?,
    val requestedAt: Instant?,
    val processedAt: Instant?,
    val expiresAt: Instant?,
)
