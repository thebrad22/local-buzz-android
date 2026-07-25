package com.localbuzz.app.data.datasource.notifications

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.PrivateProfileDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.data.mapper.toWriteMap
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.NotificationPreferences
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * A narrow read/write path for just `users/{uid}/private/profile.notificationPreferences`,
 * built entirely within this chunk's ownership because `UserRepository`
 * (off-limits, `domain/repository/`) has no method that updates only the
 * notification-preferences map — its one update path
 * (`privateProfileUpdateMap`) requires passing the full
 * location/radius/interests set too, which would risk clobbering unrelated
 * fields from a settings screen that only wants to change notification
 * toggles. Merge-writing one field of the caller's own private profile is
 * exactly what `firestore.rules` already permits an owner to do — this
 * doesn't weaken anything, just writes a narrower map than the existing
 * broad update path uses.
 */
interface NotificationPreferencesDataSource {
    /** Real-time. If the private profile document doesn't exist yet (should
     * not normally happen post-onboarding), resolves to all-default
     * [NotificationPreferences] rather than an error. */
    fun observePreferences(uid: String): Flow<DomainResult<NotificationPreferences>>

    suspend fun updatePreferences(uid: String, preferences: NotificationPreferences): DomainResult<Unit>
}

class FirestoreNotificationPreferencesDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : NotificationPreferencesDataSource {

    override fun observePreferences(uid: String): Flow<DomainResult<NotificationPreferences>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid))
                .snapshotFlow()
                .map { snapshot ->
                    val dto = snapshot.toObject(PrivateProfileDto::class.java)
                    (dto?.notificationPreferences ?: com.localbuzz.app.data.dto.NotificationPreferencesDto()).toDomain()
                }
        }

    override suspend fun updatePreferences(uid: String, preferences: NotificationPreferences): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid))
                .set(
                    mapOf(
                        "notificationPreferences" to preferences.toWriteMap(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                )
                .await()
        }
}
