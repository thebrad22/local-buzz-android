package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.DataExportRequest
import kotlinx.coroutines.flow.Flow

/**
 * Owner create/read of `dataExportRequests/{requestId}` (DATA_MODEL.md,
 * APP_SPEC.md §4.6) — processing (`status` transitions, `downloadUrl`) is
 * server-only, performed by the not-yet-deployable `functions/src/functions/account/`
 * Cloud Functions (see `ACCOUNT_PRIVACY.md`).
 */
interface DataExportRepository {
    suspend fun requestExport(uid: String): DomainResult<String>

    /** Most-recent-first; the UI only ever needs to show the latest request's
     * status plus a short history. */
    fun observeExportRequests(uid: String): Flow<DomainResult<List<DataExportRequest>>>

    /** Deletes a completed export (mirrors the spec's "allow deletion of
     * generated export"). Routed through the `deleteDataExport` callable,
     * not a direct Firestore delete — `firestore.rules` denies client
     * `delete` on `dataExportRequests/{id}` outright (owner create/read
     * only), and the Storage file itself is also owner-read/server-write-only,
     * so only trusted backend logic can remove either. */
    suspend fun deleteExportRecord(requestId: String): DomainResult<Unit>

    /** [DataExportRequest.downloadUrl] is always null — a real download URL
     * is generated fresh, short-lived, on demand via the
     * `createDataExportDownload` callable (never persisted) so it can
     * actually expire per the chunk spec's "short-lived signed URL"
     * requirement. Call this right before opening the download. */
    suspend fun getDownloadUrl(requestId: String): DomainResult<String>
}
