package com.localbuzz.app.feature.account

data class AccountUiState(
    val displayName: String = "Guest",
    val isProActive: Boolean = false,
    val isSignOutDialogVisible: Boolean = false,
    val isDebugMenuAvailable: Boolean = false,
)

sealed interface AccountUiAction {
    data object SignOutRequested : AccountUiAction
    data object SignOutConfirmed : AccountUiAction
    data object SignOutDismissed : AccountUiAction
}
