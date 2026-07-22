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

@HiltViewModel
class ResetPasswordViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(ResetPasswordUiState())
    val uiState: StateFlow<ResetPasswordUiState> = _uiState.asStateFlow()

    fun onAction(action: ResetPasswordUiAction) {
        when (action) {
            is ResetPasswordUiAction.EmailChanged -> _uiState.update { it.copy(email = action.value) }
            ResetPasswordUiAction.Submit -> submit()
            ResetPasswordUiAction.InfoMessageShown -> _uiState.update { it.copy(infoMessage = null) }
        }
    }

    private fun submit() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            delay(SIMULATED_LATENCY_MS)
            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    infoMessage = "Password reset emails will be sent through Firebase Authentication " +
                        "in a later chunk.",
                )
            }
        }
    }

    private companion object {
        const val SIMULATED_LATENCY_MS = 400L
    }
}
