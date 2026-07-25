package com.localbuzz.app.feature.buzz.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.core.navigation.BuzzRoutes
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.feature.buzz.BuzzReportReasons
import com.localbuzz.app.feature.details.component.ReportSheetState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Buzz's own report screen (BUZZ.md §6) — reuses `ReportContentSheet` and
 * `ReportRepository` directly, not the shared `feature.details.report.*`
 * trio, since that screen has no seam for a custom reason list and Buzz
 * needs its own (`BuzzReportReasons`). Duplicate-submission protection
 * mirrors `EventDetailViewModel`/`SpecialDetailViewModel`/
 * `BusinessDetailViewModel`'s existing `isReportOnCooldown()` pattern
 * (in-memory last-submitted timestamp, 1-minute window) rather than
 * inventing a different mechanism for this one entity type.
 */
@HiltViewModel
class BuzzReportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reportRepository: ReportRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<BuzzRoutes.Report>()
    private var lastReportSubmittedAt: Instant? = null

    private val _uiState = MutableStateFlow(
        ReportSheetState(entityType = ReportEntityType.BUZZ_MESSAGE, entityId = route.messageId),
    )
    val uiState: StateFlow<ReportSheetState> = _uiState.asStateFlow()

    fun onReasonSelected(reason: String) {
        _uiState.update { it.copy(selectedReason = reason, errorMessage = null) }
    }

    fun onDetailsChanged(value: String) {
        _uiState.update { it.copy(details = value) }
    }

    fun onSubmit() {
        val current = _uiState.value
        if (isReportOnCooldown()) {
            _uiState.update { it.copy(cooldownActive = true) }
            return
        }
        if (!current.canSubmit) return
        val reason = current.selectedReason ?: return
        val uid = authRepository.currentUser()?.uid
        if (uid == null) {
            _uiState.update { it.copy(errorMessage = "Sign in to submit a report.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = reportRepository.createReport(
                reporterUid = uid,
                entityType = ReportEntityType.BUZZ_MESSAGE,
                entityId = route.messageId,
                reason = reason,
                details = current.details.trim().ifBlank { null },
            )
            when (result) {
                is DomainResult.Success -> {
                    lastReportSubmittedAt = clock.instant()
                    _uiState.update { it.copy(isSubmitting = false, didSubmit = true) }
                }
                is DomainResult.Failure ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = "Couldn't submit your report. Try again.") }
            }
        }
    }

    private fun isReportOnCooldown(): Boolean {
        val last = lastReportSubmittedAt ?: return false
        return Duration.between(last, clock.instant()) < REPORT_COOLDOWN
    }

    private companion object {
        val REPORT_COOLDOWN: Duration = Duration.ofMinutes(1)
    }
}
