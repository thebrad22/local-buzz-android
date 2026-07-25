package com.localbuzz.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.domain.validation.AuthValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun onAction(action: SignInUiAction) {
        when (action) {
            is SignInUiAction.EmailChanged -> _uiState.update { it.copy(email = action.value, errorMessage = null) }
            is SignInUiAction.PasswordChanged -> _uiState.update { it.copy(password = action.value) }
            SignInUiAction.Submit -> submit()
            SignInUiAction.GoogleSignInStarted -> _uiState.update { it.copy(isGoogleSignInInProgress = true) }
            is SignInUiAction.GoogleSignInSucceeded -> onGoogleIdToken(action.idToken)
            // A dismissed system credential picker is never shown as an
            // error (APP_SPEC.md).
            SignInUiAction.GoogleSignInCancelled -> _uiState.update { it.copy(isGoogleSignInInProgress = false) }
            SignInUiAction.GoogleSignInUnavailable -> _uiState.update {
                it.copy(
                    isGoogleSignInInProgress = false,
                    errorMessage = "Google Sign-In isn't available on this device right now.",
                )
            }
            is SignInUiAction.GoogleSignInFailed -> _uiState.update {
                it.copy(isGoogleSignInInProgress = false, errorMessage = "Couldn't sign in with Google. Try again.")
            }
            SignInUiAction.ErrorMessageShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun submit() {
        val email = _uiState.value.email.trim()
        val password = _uiState.value.password
        if (!AuthValidation.isValidEmail(email)) {
            _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            when (val result = authRepository.signInWithEmail(email, password)) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didSignIn = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }

    private fun onGoogleIdToken(idToken: String) {
        viewModelScope.launch {
            when (val result = authRepository.signInWithGoogle(idToken)) {
                is DomainResult.Success -> {
                    // Idempotent — safe even if this Google identity already
                    // has a fully-provisioned account (the common case here).
                    userRepository.provisionUserIfMissing(result.value.displayName)
                    _uiState.update { it.copy(isGoogleSignInInProgress = false, didSignIn = true) }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isGoogleSignInInProgress = false, errorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }
}
