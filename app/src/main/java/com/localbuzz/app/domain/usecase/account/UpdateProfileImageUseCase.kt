package com.localbuzz.app.domain.usecase.account

import android.net.Uri
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.error.onSuccess
import com.localbuzz.app.domain.repository.AccountRepository
import com.localbuzz.app.domain.repository.ProfileImageRepository
import com.localbuzz.app.domain.repository.PublicProfileRepository
import javax.inject.Inject

/**
 * Orchestrates Edit Profile's "replace photo" action across two
 * repositories: upload the new image, only then update `publicProfiles/{uid}.photoUrl`
 * to point at it, and only *then* delete the old image — never the reverse
 * order (APP_SPEC.md: "preserve old profile image until replacement upload
 * succeeds; delete replaced image safely after success"). A failure at any
 * step before the public-profile update leaves the old photo intact; a
 * failure deleting the old image after a successful update is swallowed
 * (returned as a warning, not a user-facing failure) since the user's
 * intended change already succeeded.
 */
class UpdateProfileImageUseCase @Inject constructor(
    private val profileImageRepository: ProfileImageRepository,
    private val publicProfileRepository: PublicProfileRepository,
    private val accountRepository: AccountRepository,
) {
    sealed interface Result {
        data class Success(val newPhotoUrl: String, val oldImageCleanupFailed: Boolean) : Result
        data class Failed(val error: com.localbuzz.app.domain.error.DomainError) : Result
    }

    suspend operator fun invoke(
        uid: String,
        newImageUri: Uri,
        previousPhotoUrl: String?,
        onProgress: (Float) -> Unit = {},
    ): Result {
        val uploadResult = profileImageRepository.uploadProfileImage(uid, newImageUri, onProgress)
        val newUrl = (uploadResult as? DomainResult.Success)?.value
            ?: return Result.Failed((uploadResult as DomainResult.Failure).error)

        val currentProfile = publicProfileRepository.getPublicProfile(uid)
        val bio = (currentProfile as? DomainResult.Success)?.value?.bio
        val approximateAreaLabel = (currentProfile as? DomainResult.Success)?.value?.approximateAreaLabel
        val displayName = (currentProfile as? DomainResult.Success)?.value?.displayName

        val updateResult = accountRepository.updatePublicProfileDetails(
            uid = uid,
            displayName = displayName,
            photoUrl = newUrl,
            bio = bio,
            approximateAreaLabel = approximateAreaLabel,
        )
        if (updateResult is DomainResult.Failure) {
            return Result.Failed(updateResult.error)
        }

        var cleanupFailed = false
        if (!previousPhotoUrl.isNullOrBlank()) {
            profileImageRepository.deleteProfileImage(uid, previousPhotoUrl).onSuccess { }
                .let { if (it is DomainResult.Failure) cleanupFailed = true }
        }

        return Result.Success(newUrl, cleanupFailed)
    }
}
