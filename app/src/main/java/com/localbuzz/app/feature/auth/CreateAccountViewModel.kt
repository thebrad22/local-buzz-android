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
class CreateAccountViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateAccountUiState())
    val uiState: StateFlow<CreateAccountUiState> = _uiState.asStateFlow()

    fun onAction(action: CreateAccountUiAction) {
        when (action) {
            is CreateAccountUiAction.DisplayNameChanged ->
                _uiState.update { it.copy(displayName = action.value, errorMessage = null) }
            is CreateAccountUiAction.EmailChanged ->
                _uiState.update { it.copy(email = action.value, errorMessage = null) }
            is CreateAccountUiAction.PasswordChanged -> _uiState.update { it.copy(password = action.value) }
            is CreateAccountUiAction.ConfirmPasswordChanged ->
                _uiState.update { it.copy(confirmPassword = action.value) }
            CreateAccountUiAction.Submit -> submit()
            CreateAccountUiAction.GoogleSignInStarted ->
                _uiState.update { it.copy(isGoogleSignInInProgress = true) }
            is CreateAccountUiAction.GoogleSignInSucceeded -> onGoogleIdToken(action.idToken)
            CreateAccountUiAction.GoogleSignInCancelled ->
                _uiState.update { it.copy(isGoogleSignInInProgress = false) }
            CreateAccountUiAction.GoogleSignInUnavailable -> _uiState.update {
                it.copy(
                    isGoogleSignInInProgress = false,
                    errorMessage = "Google Sign-In isn't available on this device right now.",
                )
            }
            is CreateAccountUiAction.GoogleSignInFailed -> _uiState.update {
                it.copy(isGoogleSignInInProgress = false, errorMessage = "Couldn't sign in with Google. Try again.")
            }
            CreateAccountUiAction.ErrorMessageShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun submit() {
        val state = _uiState.value
        val displayName = state.displayName.trim()
        val email = state.email.trim()

        val validationError = when {
            !AuthValidation.isValidDisplayName(displayName) ->
                "Enter a name up to ${AuthValidation.MAX_DISPLAY_NAME_LENGTH} characters."
            !AuthValidation.isValidEmail(email) -> "Enter a valid email address."
            !AuthValidation.isValidPassword(state.password) ->
                "Password must be at least ${AuthValidation.MIN_PASSWORD_LENGTH} characters."
            !AuthValidation.passwordsMatch(state.password, state.confirmPassword) -> "Passwords don't match."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            when (val result = authRepository.registerWithEmail(email, state.password)) {
                is DomainResult.Success -> {
                    // Best-effort follow-ups — a failure here doesn't block
                    // proceeding to Verify Email, which has its own Resend
                    // action, and provisioning is retried defensively at
                    // Onboarding's entry point (idempotent either way).
                    authRepository.sendEmailVerification()
                    userRepository.provisionUserIfMissing(displayName)
                    _uiState.update { it.copy(isSubmitting = false, didRegister = true) }
                }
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
                    userRepository.provisionUserIfMissing(result.value.displayName)
                    _uiState.update { it.copy(isGoogleSignInInProgress = false, didRegister = true) }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isGoogleSignInInProgress = false, errorMessage = result.error.toAuthErrorMessage())
                }
            }
        }
    }
}
