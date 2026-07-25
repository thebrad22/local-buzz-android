package com.localbuzz.app.feature.admin.verification

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessVerificationRequest
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.domain.usecase.admin.VerificationReviewDecision
import com.localbuzz.app.feature.admin.navigation.AdminRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VerificationDetailUiState(
    val isLoading: Boolean = true,
    val request: BusinessVerificationRequest? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val didComplete: Boolean = false,
)

@HiltViewModel
class VerificationDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val requestId = savedStateHandle.toRoute<AdminRoutes.VerificationDetail>().requestId

    private val _uiState = MutableStateFlow(VerificationDetailUiState())
    val uiState: StateFlow<VerificationDetailUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.getVerificationRequest(requestId)) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, request = result.value) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Couldn't load this verification request.")
                }
            }
        }
    }

    fun approve(reason: String) = review(VerificationReviewDecision.APPROVED, reason)

    fun reject(reason: String) = review(VerificationReviewDecision.REJECTED, reason)

    private fun review(decision: VerificationReviewDecision, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = adminRepository.reviewBusinessVerification(
                requestId = requestId,
                decision = decision,
                reviewReason = reason.ifBlank { null },
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didComplete = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = "Couldn't submit this review — it may not be deployed in this environment yet.")
                }
            }
        }
    }
}
