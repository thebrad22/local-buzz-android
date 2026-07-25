package com.localbuzz.app.feature.details.business

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.core.navigation.BusinessDetailRoute
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EngagementActionType
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EngagementRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.observeIsSaved
import com.localbuzz.app.feature.details.component.ReportSheetState
import com.localbuzz.app.feature.details.format.BusinessOpenStatusFormatter
import com.localbuzz.app.feature.home.format.BusinessHoursCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class BusinessDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessRepository: BusinessRepository,
    private val savedItemRepository: SavedItemRepository,
    private val reportRepository: ReportRepository,
    private val engagementRepository: EngagementRepository,
    private val authRepository: AuthRepository,
    private val homeLocationStore: HomeLocationStore,
    private val analyticsLogger: AnalyticsLogger,
    private val clock: Clock,
) : ViewModel() {

    private val businessId: String = savedStateHandle.toRoute<BusinessDetailRoute>().businessId
    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(BusinessDetailUiState())
    val uiState: StateFlow<BusinessDetailUiState> = _uiState.asStateFlow()

    private var lastReportSubmittedAt: Instant? = null

    init {
        observeBusiness()
        observeSavedState()
        analyticsLogger.logEvent("business_detail_viewed")
        recordDetailViewEngagement()
    }

    fun onAction(action: BusinessDetailAction) {
        when (action) {
            BusinessDetailAction.Back -> Unit
            BusinessDetailAction.ToggleSave -> toggleSave()
            BusinessDetailAction.Share -> recordEngagement(EngagementActionType.SHARE)
            BusinessDetailAction.Call -> recordEngagement(EngagementActionType.PHONE_OPEN)
            BusinessDetailAction.OpenWebsite -> recordEngagement(EngagementActionType.WEBSITE_OPEN)
            BusinessDetailAction.OpenDirections -> recordEngagement(EngagementActionType.DIRECTIONS)
            is BusinessDetailAction.OpenSocial -> recordEngagement(EngagementActionType.SOCIAL_OPEN)
            is BusinessDetailAction.OpenEvent -> analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "event"))
            is BusinessDetailAction.OpenSpecial -> analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "special"))
            BusinessDetailAction.ShowVerificationExplanation -> _uiState.update { it.copy(showVerificationExplanation = true) }
            BusinessDetailAction.DismissVerificationExplanation -> _uiState.update { it.copy(showVerificationExplanation = false) }
            BusinessDetailAction.OpenReportSheet -> _uiState.update {
                it.copy(reportSheet = ReportSheetState(entityType = ReportEntityType.BUSINESS, entityId = businessId, cooldownActive = isReportOnCooldown()))
            }
            BusinessDetailAction.DismissReportSheet -> _uiState.update { it.copy(reportSheet = null) }
            is BusinessDetailAction.ReportReasonSelected -> _uiState.update {
                it.copy(reportSheet = it.reportSheet?.copy(selectedReason = action.reason, errorMessage = null))
            }
            is BusinessDetailAction.ReportDetailsChanged -> _uiState.update { it.copy(reportSheet = it.reportSheet?.copy(details = action.value)) }
            BusinessDetailAction.SubmitReport -> submitReport()
            BusinessDetailAction.Retry -> observeBusiness()
            BusinessDetailAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun observeBusiness() {
        _uiState.update { it.copy(isLoading = it.business == null, error = null) }
        viewModelScope.launch {
            businessRepository.observeBusiness(businessId).collect { result ->
                when (result) {
                    is DomainResult.Success -> {
                        val business = result.value.value
                        val openState = BusinessHoursCalculator.currentState(business.hours, clock)
                        val statusText = BusinessOpenStatusFormatter.statusText(business.hours, clock)
                        _uiState.update {
                            it.copy(
                                isLoading = false, business = business, error = null,
                                isShowingCachedData = result.value.isFromCache,
                                openState = openState, openStatusText = statusText,
                            )
                        }
                        loadDistance(business.geo?.latitude, business.geo?.longitude)
                        loadContent()
                    }
                    is DomainResult.Failure -> _uiState.update { current ->
                        if (current.business != null) current else current.copy(isLoading = false, error = result.error)
                    }
                }
            }
        }
    }

    private suspend fun loadDistance(lat: Double?, lng: Double?) {
        if (lat == null || lng == null) {
            _uiState.update { it.copy(distanceMiles = null) }
            return
        }
        val center = homeLocationStore.loadActiveLocation()?.geo
        if (center == null) {
            _uiState.update { it.copy(distanceMiles = null) }
            return
        }
        _uiState.update { it.copy(distanceMiles = GeoDistance.haversineDistanceMiles(center.latitude, center.longitude, lat, lng)) }
    }

    private fun loadContent() {
        viewModelScope.launch {
            _uiState.update { it.copy(isContentLoading = true) }
            val events = businessRepository.getActiveEventsForBusiness(businessId, CONTENT_LIMIT).let { (it as? DomainResult.Success)?.value }.orEmpty()
            val specials = businessRepository.getActiveSpecialsForBusiness(businessId, CONTENT_LIMIT).let { (it as? DomainResult.Success)?.value }.orEmpty()
            _uiState.update { it.copy(activeEvents = events, activeSpecials = specials, isContentLoading = false) }
        }
    }

    private fun observeSavedState() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            savedItemRepository.observeIsSaved(currentUid, SavedItemEntityType.BUSINESS, businessId).collect { result ->
                if (result is DomainResult.Success) _uiState.update { it.copy(isSaved = result.value) }
            }
        }
    }

    private fun toggleSave() {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(transientMessage = "Sign in to save businesses.") }
            return
        }
        if (uiState.value.isSavePending) return
        val wasSaved = uiState.value.isSaved
        _uiState.update { it.copy(isSaved = !wasSaved, isSavePending = true) }
        viewModelScope.launch {
            val result = if (wasSaved) {
                savedItemRepository.unsaveItem(currentUid, SavedItemEntityType.BUSINESS, businessId)
            } else {
                savedItemRepository.saveItem(currentUid, SavedItemEntityType.BUSINESS, businessId)
            }
            _uiState.update { it.copy(isSavePending = false) }
            when (result) {
                is DomainResult.Success -> {
                    analyticsLogger.logEvent("content_saved", mapOf("content_type" to "business"))
                    recordEngagement(if (wasSaved) EngagementActionType.UNSAVE else EngagementActionType.SAVE)
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaved = wasSaved, transientMessage = "Couldn't update — try again.") }
            }
        }
    }

    private fun submitReport() {
        val sheet = uiState.value.reportSheet ?: return
        if (!sheet.canSubmit) return
        val reason = sheet.selectedReason ?: return
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(reportSheet = sheet.copy(errorMessage = "Sign in to submit a report.")) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(reportSheet = it.reportSheet?.copy(isSubmitting = true, errorMessage = null)) }
            val result = reportRepository.createReport(currentUid, ReportEntityType.BUSINESS, businessId, reason, sheet.details.trim().ifBlank { null })
            _uiState.update { current ->
                val latest = current.reportSheet ?: return@update current
                when (result) {
                    is DomainResult.Success -> {
                        lastReportSubmittedAt = clock.instant()
                        recordEngagement(EngagementActionType.REPORT_SUBMITTED)
                        current.copy(reportSheet = latest.copy(isSubmitting = false, didSubmit = true))
                    }
                    is DomainResult.Failure -> current.copy(reportSheet = latest.copy(isSubmitting = false, errorMessage = "Couldn't submit your report. Try again."))
                }
            }
        }
    }

    private fun isReportOnCooldown(): Boolean {
        val last = lastReportSubmittedAt ?: return false
        return Duration.between(last, clock.instant()) < REPORT_COOLDOWN
    }

    private fun recordDetailViewEngagement() {
        val hourBucket = DateTimeFormatter.ofPattern("yyyyMMddHH").withZone(ZoneId.of("UTC")).format(clock.instant())
        recordEngagement(EngagementActionType.DETAIL_VIEW, idempotencyKey = "detailview_${uid ?: "anon"}_business_${businessId}_$hourBucket")
    }

    private fun recordEngagement(actionType: EngagementActionType, idempotencyKey: String? = null) {
        viewModelScope.launch {
            engagementRepository.recordEngagement(SavedItemEntityType.BUSINESS, businessId, actionType, businessId, idempotencyKey)
        }
    }

    private companion object {
        const val CONTENT_LIMIT = 5
        val REPORT_COOLDOWN: Duration = Duration.ofMinutes(1)
    }
}
