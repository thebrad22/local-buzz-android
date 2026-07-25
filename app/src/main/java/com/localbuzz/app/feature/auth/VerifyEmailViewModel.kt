package com.localbuzz.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.auth.SessionCoordinator
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Never polls Firebase automatically (APP_SPEC.md: "do not continuously
 * poll without limits") — verification is only ever checked when the user
 * taps "I Have Verified", which reloads the Firebase user and trusts only
 * the fresh `isEmailVerified` value (never inferred from having sent an
 * email).
 */
@HiltViewModel
class VerifyEmailViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionCoordinator: SessionCoordinator,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VerifyEmailUiState(email = authRepository.currentUser()?.email),
    )
    val uiState: StateFlow<VerifyEmailUiState> = _uiState.asStateFlow()

    fun onAction(action: VerifyEmailUiAction) {
        when (action) {
            VerifyEmailUiAction.ResendVerification -> resend()
            VerifyEmailUiAction.CheckVerification -> checkVerification()
            VerifyEmailUiAction.SignOut -> signOut()
            VerifyEmailUiAction.MessageShown -> _uiState.update { it.copy(infoMessage = null, errorMessage = null) }
        }
    }

    private fun resend() {
        if (!_uiState.value.canResend) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingVerification = true) }
            when (val result = authRepository.sendEmailVerification()) {
                is DomainResult.Success -> {
                    _uiState.update {
                        it.copy(isSendingVerification = false, infoMessage = "Verification email sent.")
                    }
                    startCooldown()
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSendingVerification = false, errorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }

    private fun startCooldown() {
        viewModelScope.launch {
            for (remaining in RESEND_COOLDOWN_SECONDS downTo 1) {
                _uiState.update { it.copy(resendCooldownSeconds = remaining) }
                delay(1_000L)
            }
            _uiState.update { it.copy(resendCooldownSeconds = 0) }
        }
    }

    private fun checkVerification() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingVerification = true) }
            when (val result = authRepository.reloadCurrentUser()) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(
                        isCheckingVerification = false,
                        isVerified = result.value.isEmailVerified,
                        infoMessage = if (result.value.isEmailVerified) null else "Not verified yet — check your inbox.",
                    )
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isCheckingVerification = false, errorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }

    private fun signOut() {
        viewModelScope.launch {
            sessionCoordinator.signOut()
            _uiState.update { it.copy(didSignOut = true) }
        }
    }

    private companion object {
        const val RESEND_COOLDOWN_SECONDS = 60
    }
}
