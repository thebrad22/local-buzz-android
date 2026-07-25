package com.localbuzz.app.feature.auth

data class CreateAccountUiState(
    val displayName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isSubmitting: Boolean = false,
    val isGoogleSignInInProgress: Boolean = false,
    val didRegister: Boolean = false,
    val errorMessage: String? = null,
) {
    val passwordsMatch: Boolean
        get() = confirmPassword.isEmpty() || password == confirmPassword

    val canSubmit: Boolean
        get() = displayName.isNotBlank() && email.isNotBlank() && password.isNotBlank() &&
            confirmPassword.isNotBlank() && !isSubmitting
}

sealed interface CreateAccountUiAction {
    data class DisplayNameChanged(val value: String) : CreateAccountUiAction
    data class EmailChanged(val value: String) : CreateAccountUiAction
    data class PasswordChanged(val value: String) : CreateAccountUiAction
    data class ConfirmPasswordChanged(val value: String) : CreateAccountUiAction
    data object Submit : CreateAccountUiAction
    data object GoogleSignInStarted : CreateAccountUiAction
    data class GoogleSignInSucceeded(val idToken: String) : CreateAccountUiAction
    data object GoogleSignInCancelled : CreateAccountUiAction
    data object GoogleSignInUnavailable : CreateAccountUiAction
    data class GoogleSignInFailed(val message: String?) : CreateAccountUiAction
    data object ErrorMessageShown : CreateAccountUiAction
}
