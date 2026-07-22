package com.localbuzz.app.feature.auth

data class SignInUiState(
    val email: String = "",
    val password: String = "",
    val isSubmitting: Boolean = false,
    val infoMessage: String? = null,
)

sealed interface SignInUiAction {
    data class EmailChanged(val value: String) : SignInUiAction
    data class PasswordChanged(val value: String) : SignInUiAction
    data object Submit : SignInUiAction
    data object InfoMessageShown : SignInUiAction
}
