package com.localbuzz.app.feature.auth

import com.localbuzz.app.domain.model.AccountStatus

data class AccountStatusUiState(
    val status: AccountStatus = AccountStatus.UNKNOWN,
    val isLoading: Boolean = true,
    val didSignOut: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface AccountStatusUiAction {
    data object SignOut : AccountStatusUiAction
    data object ErrorMessageShown : AccountStatusUiAction
}
