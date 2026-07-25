package com.localbuzz.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.validation.AuthValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Firebase's `sendPasswordResetEmail` always succeeds from the caller's
 * point of view regardless of whether the email is registered (Firebase
 * itself doesn't reveal that) — [didSend] is set on any non-validation
 * success path, never used to imply the account exists (APP_SPEC.md's
 * "don't reveal more than Firebase already exposes", applied here too).
 */
@HiltViewModel
class ResetPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ResetPasswordUiState())
    val uiState: StateFlow<ResetPasswordUiState> = _uiState.asStateFlow()

    fun onAction(action: ResetPasswordUiAction) {
        when (action) {
            is ResetPasswordUiAction.EmailChanged ->
                _uiState.update { it.copy(email = action.value, errorMessage = null) }
            ResetPasswordUiAction.Submit -> submit()
            ResetPasswordUiAction.ErrorMessageShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun submit() {
        if (!_uiState.value.canSubmit) return // prevents rapid repeated submissions
        val email = _uiState.value.email.trim()
        if (!AuthValidation.isValidEmail(email)) {
            _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            when (val result = authRepository.sendPasswordReset(email)) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didSend = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }
}
