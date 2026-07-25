package com.localbuzz.app.feature.details.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.core.navigation.ReportRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EngagementActionType
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.EngagementRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.feature.details.component.ReportSheetState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the standalone `report/{entityType}/{entityId}` route
 * (`APP_SPEC.md`: "Create a reusable report bottom sheet or screen") — used
 * when reporting is reached without an already-loaded detail screen (a
 * business content-list row, a future notification deep link). Each detail
 * ViewModel (Event/Special/Business) owns an *inline* copy of this same
 * small amount of state/logic rather than routing through here, since they
 * already have the entity loaded and a shared `ReportRoute` round-trip would
 * add navigation, not remove code (`DETAIL_SCREENS.md`).
 */
@HiltViewModel
class ReportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository,
    private val engagementRepository: EngagementRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<ReportRoute>()
    private val entityType = ReportEntityType.fromValue(route.entityType)
    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(ReportSheetState(entityType = entityType, entityId = route.entityId))
    val uiState: StateFlow<ReportSheetState> = _uiState.asStateFlow()

    fun onReasonSelected(reason: String) {
        _uiState.update { it.copy(selectedReason = reason, errorMessage = null) }
    }

    fun onDetailsChanged(value: String) {
        _uiState.update { it.copy(details = value) }
    }

    fun onSubmit() {
        val current = _uiState.value
        if (!current.canSubmit) return
        val reason = current.selectedReason ?: return
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(errorMessage = "Sign in to submit a report.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = reportRepository.createReport(currentUid, entityType, route.entityId, reason, current.details.trim().ifBlank { null })
            when (result) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, didSubmit = true) }
                    entityType.toSavedItemEntityType()?.let { savedType ->
                        engagementRepository.recordEngagement(savedType, route.entityId, EngagementActionType.REPORT_SUBMITTED)
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isSubmitting = false, errorMessage = "Couldn't submit your report. Try again.") }
            }
        }
    }
}

private fun ReportEntityType.toSavedItemEntityType(): SavedItemEntityType? = when (this) {
    ReportEntityType.EVENT -> SavedItemEntityType.EVENT
    ReportEntityType.SPECIAL -> SavedItemEntityType.SPECIAL
    ReportEntityType.BUSINESS -> SavedItemEntityType.BUSINESS
    ReportEntityType.BUZZ_MESSAGE, ReportEntityType.USER, ReportEntityType.UNKNOWN -> null
}
