package com.localbuzz.app.feature.admin.moderation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.domain.usecase.admin.AdminContentEntityType
import com.localbuzz.app.domain.usecase.admin.ContentModerationAction
import com.localbuzz.app.domain.usecase.admin.ModerationQueueEntityType
import com.localbuzz.app.domain.usecase.admin.ModerationQueueItem
import com.localbuzz.app.feature.admin.navigation.AdminRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ModerationDetailUiState(
    val isLoading: Boolean = true,
    val item: ModerationQueueItem? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val didComplete: Boolean = false,
)

@HiltViewModel
class ModerationDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val itemId = savedStateHandle.toRoute<AdminRoutes.ModerationDetail>().itemId

    private val _uiState = MutableStateFlow(ModerationDetailUiState())
    val uiState: StateFlow<ModerationDetailUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.getModerationQueueItem(itemId)) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, item = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load this item.") }
            }
        }
    }

    fun moderate(action: ContentModerationAction, reason: String) {
        val item = _uiState.value.item ?: return
        val entityType = item.entityType.toAdminContentEntityType() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = adminRepository.moderateContent(
                entityType = entityType,
                entityId = item.entityId,
                channelId = item.channelId,
                action = action,
                reason = reason.ifBlank { null },
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didComplete = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = "Couldn't moderate this content — it may not be deployed in this environment yet.")
                }
            }
        }
    }
}

private fun ModerationQueueEntityType.toAdminContentEntityType(): AdminContentEntityType? = when (this) {
    ModerationQueueEntityType.EVENT -> AdminContentEntityType.EVENT
    ModerationQueueEntityType.SPECIAL -> AdminContentEntityType.SPECIAL
    ModerationQueueEntityType.BUSINESS -> AdminContentEntityType.BUSINESS
    ModerationQueueEntityType.BUZZ_MESSAGE -> AdminContentEntityType.BUZZ_MESSAGE
    ModerationQueueEntityType.USER, ModerationQueueEntityType.UNKNOWN -> null
}
