package com.localbuzz.app.feature.auth

data class ResetPasswordUiState(
    val email: String = "",
    val isSubmitting: Boolean = false,
    val infoMessage: String? = null,
)

sealed interface ResetPasswordUiAction {
    data class EmailChanged(val value: String) : ResetPasswordUiAction
    data object Submit : ResetPasswordUiAction
    data object InfoMessageShown : ResetPasswordUiAction
}
