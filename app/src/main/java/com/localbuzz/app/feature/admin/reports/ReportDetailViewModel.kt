package com.localbuzz.app.feature.admin.reports

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.repository.AdminRepository
import com.localbuzz.app.domain.usecase.admin.ReportResolutionAction
import com.localbuzz.app.feature.admin.navigation.AdminRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportDetailUiState(
    val isLoading: Boolean = true,
    val report: Report? = null,
    /** True when this report's entity is a user AND that user is the
     * signed-in admin themselves — mirrors `UserDetailViewModel.isSelf`, per
     * `ADMIN_OPERATIONS.md`: "Admin cannot accidentally suspend themselves
     * without elevated confirmation" applies on this path too, not just the
     * direct Users screen. */
    val isSelf: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val showSelfSuspensionConfirmation: Boolean = false,
    val didComplete: Boolean = false,
)

@HiltViewModel
class ReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val reportId = savedStateHandle.toRoute<AdminRoutes.ReportDetail>().reportId

    private val _uiState = MutableStateFlow(ReportDetailUiState())
    val uiState: StateFlow<ReportDetailUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.getReport(reportId)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        report = result.value,
                        isSelf = result.value.entityType == ReportEntityType.USER &&
                            result.value.entityId == adminRepository.currentUserUid(),
                    )
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load this report.") }
            }
        }
    }

    /** Called before submitting a `SUSPEND_USER` resolution. Routes through
     * the same elevated-confirmation gate as `UserDetailViewModel.requestSuspend`
     * when the reported user is the caller's own account; every other
     * action (and a suspend of someone else) proceeds straight to
     * [resolve]. */
    fun requestResolve(action: ReportResolutionAction, note: String) {
        if (action == ReportResolutionAction.SUSPEND_USER && _uiState.value.isSelf) {
            _uiState.update { it.copy(showSelfSuspensionConfirmation = true) }
        } else {
            resolve(action, note)
        }
    }

    fun dismissSelfSuspensionConfirmation() {
        _uiState.update { it.copy(showSelfSuspensionConfirmation = false) }
    }

    fun resolve(action: ReportResolutionAction, note: String, confirmSelfSuspension: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, showSelfSuspensionConfirmation = false) }
            val result = adminRepository.resolveReport(
                reportId = reportId,
                action = action,
                note = note.ifBlank { null },
                confirmSelfSuspension = if (action == ReportResolutionAction.SUSPEND_USER) confirmSelfSuspension else null,
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, didComplete = true) }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = "Couldn't resolve this report — it may not be deployed in this environment yet.",
                    )
                }
            }
        }
    }
}
