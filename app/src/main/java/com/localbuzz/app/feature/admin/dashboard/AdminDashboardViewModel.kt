package com.localbuzz.app.feature.admin.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.domain.usecase.admin.AdminDashboardCounters
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminDashboardUiState(
    val isLoading: Boolean = true,
    val counters: AdminDashboardCounters? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class AdminDashboardViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminDashboardUiState())
    val uiState: StateFlow<AdminDashboardUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.getDashboardCounters()) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, counters = result.value) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Couldn't load the admin dashboard.")
                }
            }
        }
    }
}
