package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.SavedItemDto
import com.localbuzz.app.data.mapper.savedItemCreateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.SavedItemRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class SavedItemRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : SavedItemRepository {

    override suspend fun saveItem(uid: String, entityType: SavedItemEntityType, entityId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val savedItemId = FirestorePaths.savedItemId(entityType.value, entityId)
            firestoreLazy.get().document(FirestorePaths.savedItemDoc(uid, savedItemId))
                .set(savedItemCreateMap(entityType, entityId))
                .await()
        }

    override suspend fun unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val savedItemId = FirestorePaths.savedItemId(entityType.value, entityId)
            firestoreLazy.get().document(FirestorePaths.savedItemDoc(uid, savedItemId)).delete().await()
        }

    override fun observeSavedItems(uid: String): Flow<DomainResult<List<SavedItem>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get()
                .collection("${FirestorePaths.USERS}/$uid/${FirestorePaths.SAVED_ITEMS_SUBCOLLECTION}")
                .snapshotFlow()
                .map { snapshot -> snapshot.documents.mapNotNull { it.toObject(SavedItemDto::class.java)?.toDomain(uid) } }
        }
}
