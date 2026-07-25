package com.localbuzz.app.feature.account.editprofile

import com.localbuzz.app.domain.model.GenderOption

data class EditProfileUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val displayName: String = "",
    val bio: String = "",
    val approximateAreaLabel: String = "",
    val photoUrl: String? = null,
    val pendingLocalPhotoUri: String? = null,
    val photoUploadProgress: Float? = null,
    val dateOfBirth: String = "",
    val gender: GenderOption? = null,
    val customGenderText: String = "",
    val errorMessage: String? = null,
    val saveSucceeded: Boolean = false,
) {
    val displayNameError: String?
        get() = if (displayName.length > 60) "Keep it under 60 characters." else null

    val bioError: String?
        get() = if (bio.length > 280) "Keep it under 280 characters." else null

    val canSave: Boolean
        get() = !isSaving && displayName.isNotBlank() && displayNameError == null && bioError == null
}

sealed interface EditProfileUiAction {
    data class DisplayNameChanged(val value: String) : EditProfileUiAction
    data class BioChanged(val value: String) : EditProfileUiAction
    data class AreaLabelChanged(val value: String) : EditProfileUiAction
    data class PhotoSelected(val localUri: String) : EditProfileUiAction
    data object PhotoRemoved : EditProfileUiAction
    data class DateOfBirthChanged(val isoDate: String) : EditProfileUiAction
    data class GenderSelected(val gender: GenderOption?) : EditProfileUiAction
    data class CustomGenderTextChanged(val value: String) : EditProfileUiAction
    data object Save : EditProfileUiAction
    data object ErrorShown : EditProfileUiAction
}
