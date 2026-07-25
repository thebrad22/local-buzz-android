package com.localbuzz.app.feature.admin.users

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.feature.admin.navigation.AdminRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UserDetailUiState(
    val isLoading: Boolean = true,
    val user: UserAccount? = null,
    val isSelf: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val showSelfSuspensionConfirmation: Boolean = false,
    val didComplete: Boolean = false,
)

@HiltViewModel
class UserDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val targetUid = savedStateHandle.toRoute<AdminRoutes.UserDetail>().uid

    private val _uiState = MutableStateFlow(UserDetailUiState())
    val uiState: StateFlow<UserDetailUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.getUser(targetUid)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(isLoading = false, user = result.value, isSelf = targetUid == adminRepository.currentUserUid())
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load this account.") }
            }
        }
    }

    /** Called from the "Suspend" button. Surfaces an extra confirmation step
     * when the target is the admin's own account, per
     * `ADMIN_OPERATIONS.md`: "Admin cannot accidentally suspend themselves
     * without elevated confirmation." */
    fun requestSuspend() {
        if (_uiState.value.isSelf) {
            _uiState.update { it.copy(showSelfSuspensionConfirmation = true) }
        } else {
            _uiState.update { it.copy(showSelfSuspensionConfirmation = false) }
        }
    }

    fun dismissSelfSuspensionConfirmation() {
        _uiState.update { it.copy(showSelfSuspensionConfirmation = false) }
    }

    fun suspend(reason: String, confirmSelf: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, showSelfSuspensionConfirmation = false) }
            val result = adminRepository.suspendAccount(
                targetUid = targetUid,
                reason = reason,
                confirmSelfSuspension = if (_uiState.value.isSelf) confirmSelf else null,
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didComplete = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = "Couldn't suspend this account — it may not be deployed in this environment yet.")
                }
            }
        }
    }

    fun reactivate(note: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val result = adminRepository.reactivateAccount(targetUid, note.ifBlank { null })) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didComplete = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = "Couldn't reactivate this account — it may not be deployed in this environment yet.")
                }
            }
        }
    }
}
