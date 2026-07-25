package com.localbuzz.app.feature.auth

data class SignInUiState(
    val email: String = "",
    val password: String = "",
    val isSubmitting: Boolean = false,
    val isGoogleSignInInProgress: Boolean = false,
    val didSignIn: Boolean = false,
    val errorMessage: String? = null,
) {
    val canSubmit: Boolean get() = email.isNotBlank() && password.isNotBlank() && !isSubmitting
}

sealed interface SignInUiAction {
    data class EmailChanged(val value: String) : SignInUiAction
    data class PasswordChanged(val value: String) : SignInUiAction
    data object Submit : SignInUiAction
    data object GoogleSignInStarted : SignInUiAction
    data class GoogleSignInSucceeded(val idToken: String) : SignInUiAction
    /** A dismissed system credential picker — never shown as an error. */
    data object GoogleSignInCancelled : SignInUiAction
    data object GoogleSignInUnavailable : SignInUiAction
    data class GoogleSignInFailed(val message: String?) : SignInUiAction
    data object ErrorMessageShown : SignInUiAction
}
