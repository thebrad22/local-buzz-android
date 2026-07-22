package com.localbuzz.app.feature.auth

data class CreateAccountUiState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isSubmitting: Boolean = false,
    val infoMessage: String? = null,
) {
    val passwordsMatch: Boolean
        get() = confirmPassword.isEmpty() || password == confirmPassword
}

sealed interface CreateAccountUiAction {
    data class EmailChanged(val value: String) : CreateAccountUiAction
    data class PasswordChanged(val value: String) : CreateAccountUiAction
    data class ConfirmPasswordChanged(val value: String) : CreateAccountUiAction
    data object Submit : CreateAccountUiAction
    data object InfoMessageShown : CreateAccountUiAction
}
