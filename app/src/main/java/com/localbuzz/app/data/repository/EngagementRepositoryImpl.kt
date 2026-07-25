package com.localbuzz.app.data.repository

import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EngagementActionType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.EngagementRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class EngagementRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val dispatcherProvider: DispatcherProvider,
) : EngagementRepository {

    override suspend fun recordEngagement(
        entityType: SavedItemEntityType,
        entityId: String,
        actionType: EngagementActionType,
        businessId: String?,
        idempotencyKey: String?,
    ): DomainResult<Unit> = functionsCall(firebaseAvailability, dispatcherProvider) {
        val payload = buildMap<String, Any> {
            put("entityType", entityType.value)
            put("entityId", entityId)
            put("actionType", actionType.value)
            businessId?.let { put("businessId", it) }
            idempotencyKey?.let { put("idempotencyKey", it) }
        }
        functionsLazy.get().getHttpsCallable("recordEngagement").call(payload).await()
        Unit
    }
}
