package com.localbuzz.app.feature.admin.moderation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.domain.usecase.admin.ModerationQueueItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ModerationQueueUiState(
    val isLoading: Boolean = true,
    val items: List<ModerationQueueItem> = emptyList(),
    val errorMessage: String? = null,
)

@HiltViewModel
class ModerationQueueViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModerationQueueUiState())
    val uiState: StateFlow<ModerationQueueUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.listModerationQueue()) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, items = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load the moderation queue.") }
            }
        }
    }
}
