package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.account.OwnedBusinessesDataSource
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.data.dto.AccountDeletionRequestDto
import com.localbuzz.app.data.mapper.toWriteMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountDeletionRequest
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessDisposition
import com.localbuzz.app.domain.repository.AccountDeletionRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class AccountDeletionRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val dispatcherProvider: DispatcherProvider,
    private val ownedBusinessesDataSource: OwnedBusinessesDataSource,
) : AccountDeletionRepository {

    override suspend fun getOwnedBusinesses(uid: String): DomainResult<List<Business>> =
        ownedBusinessesDataSource.getOwnedBusinesses(uid)

    // Routed through the `requestAccountDeletion` callable, not a direct
    // Firestore create — the same "server-side rate limiting/idempotency
    // and recent-auth verification a Firestore-rules check can't express"
    // reasoning as `DataExportRepositoryImpl.requestExport`. See
    // `functions/src/functions/account/requestAccountDeletion.ts`.
    override suspend fun requestDeletion(
        uid: String,
        businessDispositions: List<BusinessDisposition>,
        acknowledgedSubscriptionWarning: Boolean,
    ): DomainResult<String> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = mapOf(
            "businessDispositions" to businessDispositions.map { it.toWriteMap() },
            "acknowledgedSubscriptionWarning" to acknowledgedSubscriptionWarning,
        )
        val result = functionsLazy.get().getHttpsCallable("requestAccountDeletion").call(payload).await()
        (result.data as? Map<*, *>)?.get("requestId") as? String ?: error("Missing requestId in response")
    }

    // No orderBy — same "avoid a composite index this chunk can't add"
    // reasoning as DataExportRepositoryImpl; at most one active deletion
    // request is expected per user, so an in-memory max-by is sufficient.
    override fun observeLatestDeletionRequest(uid: String): Flow<DomainResult<AccountDeletionRequest?>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().collection(FirestorePaths.ACCOUNT_DELETION_REQUESTS)
                .whereEqualTo("uid", uid)
                .snapshotFlow()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(AccountDeletionRequestDto::class.java)?.toDomain() }
                        .maxByOrNull { it.requestedAt ?: java.time.Instant.EPOCH }
                }
        }

    override suspend fun cancelDeletion(requestId: String): DomainResult<Unit> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            functionsLazy.get().getHttpsCallable("cancelAccountDeletion").call(mapOf("requestId" to requestId)).await()
            Unit
        }
}
