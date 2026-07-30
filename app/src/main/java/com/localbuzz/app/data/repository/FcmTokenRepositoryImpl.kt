package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.dto.FcmTokenInfoDto
import com.localbuzz.app.data.mapper.fcmTokenCreateMap
import com.localbuzz.app.data.mapper.fcmTokenTouchLastSeenMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform
import com.localbuzz.app.domain.model.FcmTokenInfo
import com.localbuzz.app.domain.repository.FcmTokenRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class FcmTokenRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : FcmTokenRepository {

    override suspend fun registerToken(
        uid: String,
        tokenId: String,
        token: String,
        platform: FcmPlatform,
        appVersion: String?,
        deviceLabel: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        firestoreLazy.get().document(FirestorePaths.fcmTokenDoc(uid, tokenId))
            .set(fcmTokenCreateMap(token, platform, appVersion, deviceLabel))
            .await()
    }

    override suspend fun getToken(uid: String, tokenId: String): DomainResult<FcmTokenInfo?> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.fcmTokenDoc(uid, tokenId))
                .get()
                .await()
                .toObject(FcmTokenInfoDto::class.java)
                ?.toDomain(uid)
        }

    override suspend fun touchLastSeen(uid: String, tokenId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.fcmTokenDoc(uid, tokenId))
                .update(fcmTokenTouchLastSeenMap())
                .await()
        }

    override suspend fun deleteToken(uid: String, tokenId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.fcmTokenDoc(uid, tokenId)).delete().await()
        }
}
