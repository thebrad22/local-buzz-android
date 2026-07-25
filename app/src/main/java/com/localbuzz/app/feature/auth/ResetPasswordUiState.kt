package com.localbuzz.app.feature.auth

data class ResetPasswordUiState(
    val email: String = "",
    val isSubmitting: Boolean = false,
    val didSend: Boolean = false,
    val errorMessage: String? = null,
) {
    val canSubmit: Boolean get() = email.isNotBlank() && !isSubmitting && !didSend
}

sealed interface ResetPasswordUiAction {
    data class EmailChanged(val value: String) : ResetPasswordUiAction
    data object Submit : ResetPasswordUiAction
    data object ErrorMessageShown : ResetPasswordUiAction
}
