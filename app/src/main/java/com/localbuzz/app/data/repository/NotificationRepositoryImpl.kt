package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.AppNotificationDto
import com.localbuzz.app.data.mapper.notificationMarkReadMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AppNotification
import com.localbuzz.app.domain.repository.NotificationRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class NotificationRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : NotificationRepository {

    override fun observeNotifications(uid: String, limit: Int): Flow<DomainResult<List<AppNotification>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get()
                .collection("${FirestorePaths.NOTIFICATIONS}/$uid/${FirestorePaths.NOTIFICATION_ITEMS_SUBCOLLECTION}")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .snapshotFlow()
                .map { snapshot -> snapshot.documents.mapNotNull { it.toObject(AppNotificationDto::class.java)?.toDomain(uid) } }
        }

    override suspend fun markNotificationRead(uid: String, notificationId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.notificationDoc(uid, notificationId))
                .update(notificationMarkReadMap())
                .await()
        }
}
