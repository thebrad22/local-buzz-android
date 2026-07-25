package com.localbuzz.app.data.datasource.account

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.dto.BusinessDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Read-only "which businesses does this uid own" lookup for the account
 * deletion flow's business-disposition step. No existing
 * [com.localbuzz.app.domain.repository.BusinessRepository] method queries by
 * `ownerUid` (that repository's nearby-radius queries are the only reads
 * built so far) — kept as its own narrow datasource under this chunk's
 * `data/datasource/account/` ownership rather than adding a method to a
 * repository interface this chunk doesn't own. Only businesses the account
 * *owns* are returned (not ones it merely manages) — matching
 * `AccountDeletionRequest`'s "your businesses" framing; a manager who isn't
 * the owner never blocks on this step, since ownership (not management)
 * transfers or deactivates on deletion.
 */
class OwnedBusinessesDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) {
    suspend fun getOwnedBusinesses(uid: String): DomainResult<List<Business>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().collection(FirestorePaths.BUSINESSES)
                .whereEqualTo("ownerUid", uid)
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(BusinessDto::class.java)?.toDomain() }
        }
}
