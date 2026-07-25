package com.localbuzz.app.data.datasource.business

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.dto.BusinessDto
import com.localbuzz.app.data.mapper.runCatchingFirestore
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * "My Businesses" query — every business a `uid` owns or manages. There is
 * no single Firestore query for "ownerUid == uid OR managerUids contains
 * uid" (Firestore doesn't support cross-field `OR`), so this runs both
 * queries and merges by document ID. This is the real gap identified during
 * recon: `BusinessRepository` had no method for this at all.
 */
class MyBusinessesDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) {
    suspend fun getBusinessesFor(uid: String): DomainResult<List<Business>> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        return withContext(dispatcherProvider.io) {
            runCatchingFirestore { fetchBusinessesFor(uid) }
        }
    }

    private suspend fun fetchBusinessesFor(uid: String): List<Business> {
        val firestore = firestoreLazy.get()
        val ownedSnapshot = firestore.collection(FirestorePaths.BUSINESSES)
            .whereEqualTo("ownerUid", uid)
            .get()
            .await()
        val managedSnapshot = firestore.collection(FirestorePaths.BUSINESSES)
            .whereArrayContains("managerUids", uid)
            .get()
            .await()

        val merged = LinkedHashMap<String, Business>()
        (ownedSnapshot.documents + managedSnapshot.documents).forEach { document ->
            document.toObject(BusinessDto::class.java)?.toDomain()?.let { merged[it.id] = it }
        }
        return merged.values.sortedByDescending { it.updatedAt }
    }
}
