package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.datasource.functions.callableCall
import com.localbuzz.app.data.dto.PrivateProfileDto
import com.localbuzz.app.data.dto.UserAccountDto
import com.localbuzz.app.data.mapper.privateProfileCreateMap
import com.localbuzz.app.data.mapper.privateProfileUpdateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.data.mapper.userAccountCreateMap
import com.localbuzz.app.data.mapper.userAccountSelfServiceUpdateMap
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.UserAccount
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val dispatcherProvider: DispatcherProvider,
) : com.localbuzz.app.domain.repository.UserRepository {

    // In-memory only, per process — deliberately not persisted, so a fresh
    // process always sends one lastActiveAt touch, then throttles. This
    // trades a little extra write on cold start for not needing a DataStore
    // round-trip just to decide whether to write a single timestamp field.
    @Volatile
    private var lastActiveUpdatedAtMillis: Long = 0L

    override suspend fun getUserAccount(uid: String): DomainResult<UserAccount> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.userDoc(uid)).get().await()
            snapshot.toObject(UserAccountDto::class.java)!!.toDomain()
        }

    override fun observeUserAccount(uid: String): Flow<DomainResult<UserAccount>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.userDoc(uid)).snapshotFlow()
                .map { it.toObject(UserAccountDto::class.java)!!.toDomain() }
        }

    override suspend fun createUserAccount(
        uid: String,
        email: String?,
        displayName: String?,
        photoUrl: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        firestoreLazy.get().document(FirestorePaths.userDoc(uid))
            .set(userAccountCreateMap(email, displayName, photoUrl))
            .await()
    }

    override suspend fun updateUserAccountSelfService(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        onboardingComplete: Boolean?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        firestoreLazy.get().document(FirestorePaths.userDoc(uid))
            .update(userAccountSelfServiceUpdateMap(displayName, photoUrl, onboardingComplete, touchLastActive = true))
            .await()
    }

    override suspend fun provisionUserIfMissing(displayName: String?): DomainResult<Unit> =
        callableCall<Unit>(
            firebaseAvailability = firebaseAvailability,
            functionsLazy = functionsLazy,
            dispatcherProvider = dispatcherProvider,
            functionName = PROVISION_FUNCTION_NAME,
            payload = mapOf("displayName" to displayName),
        ) { }

    override suspend fun updateLastActive(uid: String): DomainResult<Unit> {
        val now = System.currentTimeMillis()
        if (now - lastActiveUpdatedAtMillis < LAST_ACTIVE_THROTTLE_MS) {
            return DomainResult.Success(Unit)
        }
        val result: DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.userDoc(uid))
                .update(userAccountSelfServiceUpdateMap(touchLastActive = true))
                .await()
            Unit
        }
        if (result is DomainResult.Success) lastActiveUpdatedAtMillis = now
        return result
    }

    override suspend fun getPrivateProfile(uid: String): DomainResult<PrivateProfile> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid)).get().await()
            snapshot.toObject(PrivateProfileDto::class.java)!!.toDomain(uid)
        }

    override fun observePrivateProfile(uid: String): Flow<DomainResult<PrivateProfile>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid)).snapshotFlow()
                .map { it.toObject(PrivateProfileDto::class.java)!!.toDomain(uid) }
        }

    override suspend fun createPrivateProfile(uid: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid))
                .set(privateProfileCreateMap())
                .await()
        }

    override suspend fun updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val updateMap = privateProfileUpdateMap(
            homeLocationLabel, homeGeo, homeGeohash, homeCity, homeState, homeCountry,
            timezone, searchRadiusMiles, interests, notificationPreferences,
        )
        firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid)).update(updateMap).await()
    }

    private companion object {
        const val PROVISION_FUNCTION_NAME = "provisionUserProfile"

        // "No more than once every several hours" (APP_SPEC.md) — 4 hours
        // comfortably satisfies that without needing a persisted timestamp.
        const val LAST_ACTIVE_THROTTLE_MS = 4 * 60 * 60 * 1000L
    }
}
