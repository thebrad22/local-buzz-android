package com.localbuzz.app.feature.admin.verification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessVerificationRequest
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VerificationQueueUiState(
    val isLoading: Boolean = true,
    val requests: List<BusinessVerificationRequest> = emptyList(),
    val errorMessage: String? = null,
)

@HiltViewModel
class VerificationQueueViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VerificationQueueUiState())
    val uiState: StateFlow<VerificationQueueUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.listPendingVerificationRequests()) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, requests = result.value) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Couldn't load verification requests.")
                }
            }
        }
    }
}
