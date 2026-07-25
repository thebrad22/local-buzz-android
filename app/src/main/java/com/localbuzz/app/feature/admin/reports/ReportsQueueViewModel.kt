package com.localbuzz.app.feature.admin.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportsQueueUiState(
    val isLoading: Boolean = true,
    val reports: List<Report> = emptyList(),
    val errorMessage: String? = null,
)

@HiltViewModel
class ReportsQueueViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsQueueUiState())
    val uiState: StateFlow<ReportsQueueUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.listOpenReports()) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, reports = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load reports.") }
            }
        }
    }
}
