package com.localbuzz.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.auth.SessionCoordinator
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs both `AccountStatusRoute` and `DeletionPendingRoute` — observes the
 * live account document itself (rather than trusting a value passed at
 * navigation time) so the displayed status is never stale, e.g. if an admin
 * lifts a suspension while this screen happens to be open.
 */
@HiltViewModel
class AccountStatusViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val sessionCoordinator: SessionCoordinator,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountStatusUiState())
    val uiState: StateFlow<AccountStatusUiState> = _uiState.asStateFlow()

    init {
        val uid = authRepository.currentUser()?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false) }
        } else {
            viewModelScope.launch {
                userRepository.observeUserAccount(uid).collect { result ->
                    when (result) {
                        is DomainResult.Success -> _uiState.update {
                            it.copy(isLoading = false, status = result.value.accountStatus)
                        }
                        is DomainResult.Failure -> _uiState.update {
                            it.copy(isLoading = false, errorMessage = result.error.toAuthErrorMessage())
                        }
                    }
                }
            }
        }
    }

    fun onAction(action: AccountStatusUiAction) {
        when (action) {
            AccountStatusUiAction.SignOut -> signOut()
            AccountStatusUiAction.ErrorMessageShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun signOut() {
        viewModelScope.launch {
            sessionCoordinator.signOut()
            _uiState.update { it.copy(didSignOut = true) }
        }
    }
}
