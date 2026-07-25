package com.localbuzz.app.feature.admin.content

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.admin.FeaturableEntityType
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContentUiState(
    val entityType: FeaturableEntityType = FeaturableEntityType.EVENT,
    val entityId: String = "",
    val isSubmitting: Boolean = false,
    val resultMessage: String? = null,
    val errorMessage: String? = null,
)

/** Feature/unfeature editorial placement — a direct entity-type + ID form
 * rather than a browse list, since there's no existing "browse all
 * content" admin query in scope for this chunk (`ADMIN_OPERATIONS.md`'s
 * "minimum secure administration" framing) — an admin finds the ID from
 * the regular app or from `adminAuditLogs`/reports/moderation screens. */
@HiltViewModel
class ContentViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContentUiState())
    val uiState: StateFlow<ContentUiState> = _uiState

    fun onEntityTypeChanged(entityType: FeaturableEntityType) {
        _uiState.update { it.copy(entityType = entityType, resultMessage = null, errorMessage = null) }
    }

    fun onEntityIdChanged(entityId: String) {
        _uiState.update { it.copy(entityId = entityId, resultMessage = null, errorMessage = null) }
    }

    fun setFeatured(featured: Boolean) {
        val state = _uiState.value
        if (state.entityId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, resultMessage = null, errorMessage = null) }
            val result = adminRepository.setContentFeatured(state.entityType, state.entityId.trim(), featured)
            when (result) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(isSubmitting = false, resultMessage = if (featured) "Marked as featured." else "Unfeatured.")
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = "Couldn't update this content — it may not be deployed in this environment yet.")
                }
            }
        }
    }
}
