package com.localbuzz.app.feature.auth

data class VerifyEmailUiState(
    val email: String? = null,
    val isVerified: Boolean = false,
    val didSignOut: Boolean = false,
    val isSendingVerification: Boolean = false,
    val isCheckingVerification: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    val infoMessage: String? = null,
    val errorMessage: String? = null,
) {
    val canResend: Boolean get() = !isSendingVerification && resendCooldownSeconds <= 0
}

sealed interface VerifyEmailUiAction {
    data object ResendVerification : VerifyEmailUiAction
    data object CheckVerification : VerifyEmailUiAction
    data object SignOut : VerifyEmailUiAction
    data object MessageShown : VerifyEmailUiAction
}
