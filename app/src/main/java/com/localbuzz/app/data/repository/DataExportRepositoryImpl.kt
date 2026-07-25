package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.data.dto.DataExportRequestDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.DataExportRequest
import com.localbuzz.app.domain.repository.DataExportRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class DataExportRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val dispatcherProvider: DispatcherProvider,
) : DataExportRepository {

    // Routed through the `requestDataExport` callable, not a direct
    // Firestore create — the backend requirements (rate limiting,
    // idempotency, "no unbounded export in one memory-heavy operation") need
    // server-side (Admin SDK) logic a Firestore-rules create-time check
    // can't express. See `functions/src/functions/account/requestDataExport.ts`.
    override suspend fun requestExport(uid: String): DomainResult<String> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val result = functionsLazy.get().getHttpsCallable("requestDataExport").call(emptyMap<String, Any>()).await()
            (result.data as? Map<*, *>)?.get("requestId") as? String ?: error("Missing requestId in response")
        }

    // No orderBy clause (would need a composite index — see
    // INTEGRATION_REQUIREMENTS.md) — a single owner's export-request history
    // is always small, so sorting the already uid-filtered result in memory
    // is simpler and avoids a firestore.indexes.json change this chunk can't
    // make itself (that file is out of ownership).
    override fun observeExportRequests(uid: String): Flow<DomainResult<List<DataExportRequest>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().collection(FirestorePaths.DATA_EXPORT_REQUESTS)
                .whereEqualTo("uid", uid)
                .snapshotFlow()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(DataExportRequestDto::class.java)?.toDomain() }
                        .sortedByDescending { it.requestedAt }
                }
        }

    override suspend fun deleteExportRecord(requestId: String): DomainResult<Unit> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            functionsLazy.get().getHttpsCallable("deleteDataExport").call(mapOf("requestId" to requestId)).await()
            Unit
        }

    override suspend fun getDownloadUrl(requestId: String): DomainResult<String> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val result = functionsLazy.get().getHttpsCallable("createDataExportDownload")
                .call(mapOf("requestId" to requestId)).await()
            (result.data as? Map<*, *>)?.get("downloadUrl") as? String ?: error("Missing downloadUrl in response")
        }
}
