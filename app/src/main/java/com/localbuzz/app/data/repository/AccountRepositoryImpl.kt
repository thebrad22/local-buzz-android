package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountSummary
import com.localbuzz.app.domain.repository.AccountRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class AccountRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
    private val userRepository: com.localbuzz.app.domain.repository.UserRepository,
    private val publicProfileRepository: com.localbuzz.app.domain.repository.PublicProfileRepository,
) : AccountRepository {

    override fun observeAccountSummary(uid: String): Flow<DomainResult<AccountSummary>> =
        combine(
            userRepository.observeUserAccount(uid),
            publicProfileRepository.observePublicProfile(uid),
        ) { userResult, publicResult ->
            val user = (userResult as? DomainResult.Success)?.value
            val public = (publicResult as? DomainResult.Success)?.value
            if (user == null) {
                (userResult as? DomainResult.Failure) ?: DomainResult.Failure(DomainError.Unknown())
            } else {
                DomainResult.Success(
                    AccountSummary(
                        uid = uid,
                        displayName = public?.displayName ?: user.displayName,
                        photoUrl = public?.photoUrl ?: user.photoUrl,
                        bio = public?.bio,
                        approximateAreaLabel = public?.approximateAreaLabel,
                        supporterBadge = public?.supporterBadge ?: false,
                        roles = user.roles,
                        isBusinessOwner = user.isBusinessOwner,
                        accountStatus = user.accountStatus,
                    ),
                )
            }
        }

    override suspend fun updatePublicProfileDetails(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?,
    ): DomainResult<Unit> = publicProfileRepository.updatePublicProfile(uid, displayName, photoUrl, bio, approximateAreaLabel)

    override suspend fun updatePrivateDetails(uid: String, dateOfBirth: String?, gender: String?): DomainResult<Unit> {
        val current = userRepository.getPrivateProfile(uid)
        val profile = (current as? DomainResult.Success)?.value
            ?: return (current as? DomainResult.Failure) ?: DomainResult.Failure(DomainError.Unknown())

        return userRepository.updatePrivateProfile(
            uid = uid,
            homeLocationLabel = profile.homeLocationLabel,
            homeGeo = profile.homeGeo,
            homeGeohash = profile.homeGeohash,
            homeCity = profile.homeCity,
            homeState = profile.homeState,
            homeCountry = profile.homeCountry,
            timezone = profile.timezone,
            searchRadiusMiles = profile.searchRadiusMiles,
            interests = profile.interests,
            notificationPreferences = profile.notificationPreferences,
            dateOfBirth = dateOfBirth,
            gender = gender,
        )
    }

    override suspend fun updateRecentLocationLabels(uid: String, labels: List<String>): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.privateProfileDoc(uid))
                .update(
                    mapOf(
                        "recentLocationLabels" to labels,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
        }
}
