package com.localbuzz.app.feature.account.editprofile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GenderOption
import com.localbuzz.app.domain.repository.AccountRepository
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.ProfileImageRepository
import com.localbuzz.app.domain.repository.PublicProfileRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.domain.usecase.account.UpdateProfileImageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val publicProfileRepository: PublicProfileRepository,
    private val userRepository: UserRepository,
    private val accountRepository: AccountRepository,
    private val profileImageRepository: ProfileImageRepository,
    private val updateProfileImageUseCase: UpdateProfileImageUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid

    // Preserves the last-loaded (unedited) values so Cancel can restore them
    // and a failed save doesn't leave the form in a half-changed state the
    // user didn't ask for (chunk spec: "restore previous selection after
    // failure", applied here to the whole form, not just interests).
    private var loadedState: EditProfileUiState = EditProfileUiState()

    init {
        load()
    }

    private fun load() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            val publicResult = publicProfileRepository.getPublicProfile(currentUid)
            val privateResult = userRepository.getPrivateProfile(currentUid)
            val public = (publicResult as? DomainResult.Success)?.value
            val private = (privateResult as? DomainResult.Success)?.value

            if (public == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load your profile.") }
                return@launch
            }

            val genderId = private?.gender
            val knownGender = genderId?.let { GenderOption.fromId(it) }
            val loaded = EditProfileUiState(
                isLoading = false,
                displayName = public.displayName.orEmpty(),
                bio = public.bio.orEmpty(),
                approximateAreaLabel = public.approximateAreaLabel.orEmpty(),
                photoUrl = public.photoUrl,
                dateOfBirth = private?.dateOfBirth.orEmpty(),
                gender = knownGender ?: if (genderId != null) GenderOption.CUSTOM else null,
                customGenderText = if (knownGender == null && genderId != null) genderId else "",
            )
            loadedState = loaded
            _uiState.value = loaded
        }
    }

    fun onAction(action: EditProfileUiAction) {
        when (action) {
            is EditProfileUiAction.DisplayNameChanged -> _uiState.update { it.copy(displayName = action.value) }
            is EditProfileUiAction.BioChanged -> _uiState.update { it.copy(bio = action.value) }
            is EditProfileUiAction.AreaLabelChanged -> _uiState.update { it.copy(approximateAreaLabel = action.value) }
            is EditProfileUiAction.PhotoSelected -> _uiState.update { it.copy(pendingLocalPhotoUri = action.localUri) }
            EditProfileUiAction.PhotoRemoved -> removePhoto()
            is EditProfileUiAction.DateOfBirthChanged -> _uiState.update { it.copy(dateOfBirth = action.isoDate) }
            is EditProfileUiAction.GenderSelected -> _uiState.update {
                it.copy(gender = action.gender, customGenderText = if (action.gender != GenderOption.CUSTOM) "" else it.customGenderText)
            }
            is EditProfileUiAction.CustomGenderTextChanged -> _uiState.update { it.copy(customGenderText = action.value.take(40)) }
            EditProfileUiAction.Save -> save()
            EditProfileUiAction.ErrorShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun removePhoto() {
        val currentUid = uid ?: return
        val currentUrl = _uiState.value.photoUrl
        _uiState.update { it.copy(photoUrl = null, pendingLocalPhotoUri = null) }
        if (!currentUrl.isNullOrBlank()) {
            viewModelScope.launch {
                accountRepository.updatePublicProfileDetails(
                    uid = currentUid,
                    displayName = _uiState.value.displayName,
                    photoUrl = null,
                    bio = _uiState.value.bio.ifBlank { null },
                    approximateAreaLabel = _uiState.value.approximateAreaLabel.ifBlank { null },
                )
                profileImageRepository.deleteProfileImage(currentUid, currentUrl)
            }
        }
    }

    private fun save() {
        val currentUid = uid ?: return
        if (!_uiState.value.canSave) return
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val pendingUri = _uiState.value.pendingLocalPhotoUri
            var photoUrl = _uiState.value.photoUrl
            if (pendingUri != null) {
                val outcome = updateProfileImageUseCase(
                    uid = currentUid,
                    newImageUri = Uri.parse(pendingUri),
                    previousPhotoUrl = loadedState.photoUrl,
                    onProgress = { progress -> _uiState.update { it.copy(photoUploadProgress = progress) } },
                )
                when (outcome) {
                    is UpdateProfileImageUseCase.Result.Success -> photoUrl = outcome.newPhotoUrl
                    is UpdateProfileImageUseCase.Result.Failed -> {
                        _uiState.update { it.copy(isSaving = false, photoUploadProgress = null, errorMessage = "Couldn't upload your photo.") }
                        return@launch
                    }
                }
            }

            val publicResult = accountRepository.updatePublicProfileDetails(
                uid = currentUid,
                displayName = _uiState.value.displayName.trim(),
                photoUrl = photoUrl,
                bio = _uiState.value.bio.trim().ifBlank { null },
                approximateAreaLabel = _uiState.value.approximateAreaLabel.trim().ifBlank { null },
            )
            if (publicResult is DomainResult.Failure) {
                _uiState.update { it.copy(isSaving = false, photoUploadProgress = null, errorMessage = "Couldn't save your profile — restoring your previous details.") }
                _uiState.value = loadedState.copy(errorMessage = _uiState.value.errorMessage)
                return@launch
            }

            val genderValue = when (_uiState.value.gender) {
                GenderOption.CUSTOM -> _uiState.value.customGenderText.trim().ifBlank { null }
                null -> null
                else -> _uiState.value.gender?.id
            }
            val privateResult = accountRepository.updatePrivateDetails(
                uid = currentUid,
                dateOfBirth = _uiState.value.dateOfBirth.ifBlank { null },
                gender = genderValue,
            )
            if (privateResult is DomainResult.Failure) {
                _uiState.update { it.copy(isSaving = false, photoUploadProgress = null, errorMessage = "Saved your profile, but couldn't save date of birth/gender.") }
                return@launch
            }

            loadedState = _uiState.value.copy(photoUrl = photoUrl, pendingLocalPhotoUri = null)
            _uiState.update {
                it.copy(isSaving = false, photoUrl = photoUrl, pendingLocalPhotoUri = null, photoUploadProgress = null, saveSucceeded = true)
            }
        }
    }
}
