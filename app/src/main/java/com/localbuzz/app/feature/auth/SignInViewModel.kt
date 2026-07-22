package com.localbuzz.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Holds Sign In form state only. There is no real Firebase Auth call yet —
 * submitting shows an honest "wiring will be added later" message instead of
 * silently succeeding or fabricating a signed-in session (APP_SPEC.md §6.1).
 */
@HiltViewModel
class SignInViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun onAction(action: SignInUiAction) {
        when (action) {
            is SignInUiAction.EmailChanged -> _uiState.update { it.copy(email = action.value) }
            is SignInUiAction.PasswordChanged -> _uiState.update { it.copy(password = action.value) }
            SignInUiAction.Submit -> submit()
            SignInUiAction.InfoMessageShown -> _uiState.update { it.copy(infoMessage = null) }
        }
    }

    private fun submit() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            delay(SIMULATED_LATENCY_MS)
            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    infoMessage = "Sign-in with Firebase Authentication will be added in a later chunk.",
                )
            }
        }
    }

    private companion object {
        const val SIMULATED_LATENCY_MS = 400L
    }
}
