package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.dto.EntitlementDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Entitlement
import com.localbuzz.app.domain.repository.EntitlementMirrorRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class EntitlementMirrorRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : EntitlementMirrorRepository {

    override suspend fun getEntitlement(uid: String): DomainResult<Entitlement> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.entitlementDoc(uid)).get().await()
            snapshot.toObject(EntitlementDto::class.java)!!.toDomain()
        }
}
