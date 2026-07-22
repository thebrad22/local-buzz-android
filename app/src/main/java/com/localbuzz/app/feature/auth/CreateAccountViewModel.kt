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
class CreateAccountViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(CreateAccountUiState())
    val uiState: StateFlow<CreateAccountUiState> = _uiState.asStateFlow()

    fun onAction(action: CreateAccountUiAction) {
        when (action) {
            is CreateAccountUiAction.EmailChanged -> _uiState.update { it.copy(email = action.value) }
            is CreateAccountUiAction.PasswordChanged -> _uiState.update { it.copy(password = action.value) }
            is CreateAccountUiAction.ConfirmPasswordChanged ->
                _uiState.update { it.copy(confirmPassword = action.value) }
            CreateAccountUiAction.Submit -> submit()
            CreateAccountUiAction.InfoMessageShown -> _uiState.update { it.copy(infoMessage = null) }
        }
    }

    private fun submit() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            delay(SIMULATED_LATENCY_MS)
            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    infoMessage = "Account creation with Firebase Authentication will be added in a later chunk.",
                )
            }
        }
    }

    private companion object {
        const val SIMULATED_LATENCY_MS = 400L
    }
}
