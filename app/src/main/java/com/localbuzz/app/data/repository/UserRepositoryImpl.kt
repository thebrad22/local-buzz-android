package com.localbuzz.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.PrivateProfileDto
import com.localbuzz.app.data.dto.UserAccountDto
import com.localbuzz.app.data.mapper.privateProfileCreateMap
import com.localbuzz.app.data.mapper.privateProfileUpdateMap
import com.localbuzz.app.data.mapper.publicProfileCreateMap
import com.localbuzz.app.data.mapper.publicProfileOnboardingCompletionMap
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
    private val authLazy: Lazy<FirebaseAuth>,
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
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val uid = requireNotNull(authLazy.get().currentUser?.uid) {
                "provisionUserIfMissing called without a signed-in user"
            }
            val email = authLazy.get().currentUser?.email
            val db = firestoreLazy.get()
            val userRef = db.document(FirestorePaths.userDoc(uid))
            val publicRef = db.document(FirestorePaths.publicProfileDoc(uid))

            db.runTransaction { transaction ->
                // Both reads before either write — required within a transaction.
                val userSnapshot = transaction.get(userRef)
                val publicSnapshot = transaction.get(publicRef)

                if (!userSnapshot.exists()) {
                    transaction.set(userRef, userAccountCreateMap(email, displayName, photoUrl = null))
                }
                if (!publicSnapshot.exists()) {
                    transaction.set(publicRef, publicProfileCreateMap(displayName, photoUrl = null))
                }
                null
            }.await()
        }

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
        dateOfBirth: String?,
        gender: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val updateMap = privateProfileUpdateMap(
            homeLocationLabel, homeGeo, homeGeohash, homeCity, homeState, homeCountry,
            timezone, searchRadiusMiles, interests, notificationPreferences, dateOfBirth, gender,
        )
        firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid)).update(updateMap).await()
    }

    override suspend fun completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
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
        dateOfBirth: String?,
        gender: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val db = firestoreLazy.get()
        val privateRef = db.document(FirestorePaths.privateProfileDoc(uid))
        val publicRef = db.document(FirestorePaths.publicProfileDoc(uid))
        val userRef = db.document(FirestorePaths.userDoc(uid))

        db.runTransaction { transaction ->
            // All reads must happen before any writes within a transaction.
            val privateSnapshot = transaction.get(privateRef)

            val privateFields = privateProfileUpdateMap(
                homeLocationLabel, homeGeo, homeGeohash, homeCity, homeState, homeCountry,
                timezone, searchRadiusMiles, interests, notificationPreferences, dateOfBirth, gender,
            )
            // Only include create-only fields the first time this document
            // is written — a merge-set re-including createdAt on every
            // retry would silently overwrite the original creation time.
            val privateMap = if (privateSnapshot.exists()) {
                privateFields
            } else {
                privateFields + mapOf(
                    "schemaVersion" to PrivateProfileDto.CURRENT_SCHEMA_VERSION,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    "recentLocationLabels" to emptyList<String>(),
                )
            }

            transaction.set(privateRef, privateMap, SetOptions.merge())
            transaction.update(publicRef, publicProfileOnboardingCompletionMap(displayName, photoUrl, homeCity))
            transaction.update(
                userRef,
                userAccountSelfServiceUpdateMap(displayName, photoUrl, onboardingComplete = true, touchLastActive = true),
            )
            null
        }.await()
    }

    private companion object {
        // "No more than once every several hours" (APP_SPEC.md) — 4 hours
        // comfortably satisfies that without needing a persisted timestamp.
        const val LAST_ACTIVE_THROTTLE_MS = 4 * 60 * 60 * 1000L
    }
}
