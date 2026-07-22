package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.BlockDto
import com.localbuzz.app.data.mapper.blockCreateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Block
import com.localbuzz.app.domain.repository.BlockRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class BlockRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : BlockRepository {

    override suspend fun blockUser(uid: String, blockedUid: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.blockedUserDoc(uid, blockedUid))
                .set(blockCreateMap(uid, blockedUid))
                .await()
        }

    override suspend fun unblockUser(uid: String, blockedUid: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.blockedUserDoc(uid, blockedUid)).delete().await()
        }

    override fun observeBlockedUsers(uid: String): Flow<DomainResult<List<Block>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get()
                .collection("${FirestorePaths.BLOCKS}/$uid/${FirestorePaths.BLOCKED_USERS_SUBCOLLECTION}")
                .snapshotFlow()
                .map { snapshot -> snapshot.documents.mapNotNull { it.toObject(BlockDto::class.java)?.toDomain(uid) } }
        }
}
