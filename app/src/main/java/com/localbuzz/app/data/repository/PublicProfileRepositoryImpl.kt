package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.PublicProfileDto
import com.localbuzz.app.data.mapper.publicProfileCreateMap
import com.localbuzz.app.data.mapper.publicProfileUpdateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.PublicProfile
import com.localbuzz.app.domain.repository.PublicProfileRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class PublicProfileRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : PublicProfileRepository {

    override suspend fun getPublicProfile(uid: String): DomainResult<PublicProfile> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.publicProfileDoc(uid)).get().await()
            snapshot.toObject(PublicProfileDto::class.java)!!.toDomain()
        }

    override fun observePublicProfile(uid: String): Flow<DomainResult<PublicProfile>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.publicProfileDoc(uid)).snapshotFlow()
                .map { it.toObject(PublicProfileDto::class.java)!!.toDomain() }
        }

    override suspend fun createPublicProfile(uid: String, displayName: String?, photoUrl: String?): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.publicProfileDoc(uid))
                .set(publicProfileCreateMap(displayName, photoUrl))
                .await()
        }

    override suspend fun updatePublicProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        firestoreLazy.get().document(FirestorePaths.publicProfileDoc(uid))
            .update(publicProfileUpdateMap(displayName, photoUrl, bio, approximateAreaLabel))
            .await()
    }
}
