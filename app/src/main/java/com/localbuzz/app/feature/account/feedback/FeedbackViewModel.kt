package com.localbuzz.app.feature.account.feedback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.PrivacyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FeedbackViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val privacyRepository: PrivacyRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedbackUiState())
    val uiState: StateFlow<FeedbackUiState> = _uiState.asStateFlow()

    fun onAction(action: FeedbackUiAction) {
        when (action) {
            is FeedbackUiAction.CategorySelected -> _uiState.update { it.copy(category = action.category) }
            is FeedbackUiAction.SubjectChanged -> _uiState.update { it.copy(subject = action.value.take(200)) }
            is FeedbackUiAction.DetailsChanged -> _uiState.update { it.copy(details = action.value.take(2000)) }
            is FeedbackUiAction.DiagnosticConsentChanged -> _uiState.update { it.copy(includeDiagnosticConsent = action.value) }
            FeedbackUiAction.Submit -> submit()
            FeedbackUiAction.ErrorShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun submit() {
        val uid = authRepository.currentUser()?.uid ?: return
        if (!_uiState.value.canSubmit) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            val state = _uiState.value
            val result = privacyRepository.submitFeedback(
                uid = uid,
                category = state.category,
                subject = state.subject.trim(),
                details = state.details.trim(),
                includeDiagnosticConsent = state.includeDiagnosticConsent,
                appVersion = BuildConfig.VERSION_NAME,
                buildNumber = BuildConfig.VERSION_CODE.toString(),
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, submitSucceeded = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSubmitting = false, errorMessage = "Couldn't send feedback — try again.") }
            }
        }
    }
}
