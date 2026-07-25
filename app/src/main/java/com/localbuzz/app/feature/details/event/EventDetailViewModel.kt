package com.localbuzz.app.feature.details.event

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.core.navigation.EventDetailRoute
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EngagementActionType
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EngagementRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.observeIsSaved
import com.localbuzz.app.feature.details.component.ReportSheetState
import com.localbuzz.app.feature.details.model.SimilarContentState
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
class EventDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val eventRepository: EventRepository,
    private val businessRepository: BusinessRepository,
    private val savedItemRepository: SavedItemRepository,
    private val reportRepository: ReportRepository,
    private val engagementRepository: EngagementRepository,
    private val authRepository: AuthRepository,
    private val homeLocationStore: HomeLocationStore,
    private val analyticsLogger: AnalyticsLogger,
    private val clock: Clock,
) : ViewModel() {

    private val eventId: String = savedStateHandle.toRoute<EventDetailRoute>().eventId
    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(EventDetailUiState())
    val uiState: StateFlow<EventDetailUiState> = _uiState.asStateFlow()

    private var lastReportSubmittedAt: Instant? = null

    init {
        observeEvent()
        observeSavedState()
        analyticsLogger.logEvent("event_detail_viewed")
        recordDetailViewEngagement()
    }

    fun onAction(action: EventDetailAction) {
        when (action) {
            EventDetailAction.Back -> Unit
            EventDetailAction.ToggleSave -> toggleSave()
            EventDetailAction.Share -> recordEngagement(EngagementActionType.SHARE)
            EventDetailAction.AddToCalendar -> recordEngagement(EngagementActionType.CALENDAR_OPEN)
            EventDetailAction.OpenDirections -> recordEngagement(EngagementActionType.DIRECTIONS)
            EventDetailAction.OpenTicket -> recordEngagement(EngagementActionType.TICKET_OPEN)
            EventDetailAction.OpenSource -> recordEngagement(EngagementActionType.SOURCE_OPEN)
            EventDetailAction.OpenBusiness -> Unit
            is EventDetailAction.OpenSimilarEvent -> analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "event"))
            EventDetailAction.OpenReportSheet -> _uiState.update {
                it.copy(reportSheet = ReportSheetState(entityType = ReportEntityType.EVENT, entityId = eventId, cooldownActive = isReportOnCooldown()))
            }
            EventDetailAction.DismissReportSheet -> _uiState.update { it.copy(reportSheet = null) }
            is EventDetailAction.ReportReasonSelected -> _uiState.update {
                it.copy(reportSheet = it.reportSheet?.copy(selectedReason = action.reason, errorMessage = null))
            }
            is EventDetailAction.ReportDetailsChanged -> _uiState.update { it.copy(reportSheet = it.reportSheet?.copy(details = action.value)) }
            EventDetailAction.SubmitReport -> submitReport()
            EventDetailAction.Retry -> observeEvent()
            EventDetailAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun observeEvent() {
        _uiState.update { it.copy(isLoading = it.event == null, error = null) }
        viewModelScope.launch {
            eventRepository.observeEvent(eventId).collect { result ->
                when (result) {
                    is DomainResult.Success -> {
                        val event = result.value.value
                        _uiState.update {
                            it.copy(isLoading = false, event = event, error = null, isShowingCachedData = result.value.isFromCache)
                        }
                        loadBusiness(event.businessId)
                        loadDistance(event.geo?.latitude, event.geo?.longitude)
                        loadSimilarEvents()
                    }
                    is DomainResult.Failure -> _uiState.update { current ->
                        if (current.event != null) current else current.copy(isLoading = false, error = result.error)
                    }
                }
            }
        }
    }

    private suspend fun loadBusiness(businessId: String?) {
        if (businessId == null) {
            _uiState.update { it.copy(business = null) }
            return
        }
        when (val result = businessRepository.getBusiness(businessId)) {
            is DomainResult.Success -> _uiState.update { it.copy(business = result.value) }
            is DomainResult.Failure -> _uiState.update { it.copy(business = null) }
        }
    }

    private suspend fun loadDistance(eventLat: Double?, eventLng: Double?) {
        if (eventLat == null || eventLng == null) {
            _uiState.update { it.copy(distanceMiles = null) }
            return
        }
        val activeLocation = homeLocationStore.loadActiveLocation()
        val center = activeLocation?.geo
        if (center == null) {
            _uiState.update { it.copy(distanceMiles = null) }
            return
        }
        val distance = GeoDistance.haversineDistanceMiles(center.latitude, center.longitude, eventLat, eventLng)
        _uiState.update { it.copy(distanceMiles = distance) }
    }

    private fun loadSimilarEvents() {
        viewModelScope.launch {
            _uiState.update { it.copy(similarEvents = SimilarContentState.Loading) }
            val event = uiState.value.event ?: return@launch
            val activeLocation = homeLocationStore.loadActiveLocation()
            val center = activeLocation?.geo ?: event.geo
            if (center == null) {
                _uiState.update { it.copy(similarEvents = SimilarContentState.Unavailable) }
                return@launch
            }
            val radius = (homeLocationStore.loadActiveRadiusMiles() ?: DEFAULT_RADIUS_MILES).toDouble()
            when (
                val result = eventRepository.getSimilarEvents(
                    eventId, event.category, center.latitude, center.longitude, radius, SIMILAR_LIMIT,
                )
            ) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(similarEvents = if (result.value.isEmpty()) SimilarContentState.Unavailable else SimilarContentState.Content(result.value))
                }
                is DomainResult.Failure -> _uiState.update { it.copy(similarEvents = SimilarContentState.Unavailable) }
            }
        }
    }

    private fun observeSavedState() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            savedItemRepository.observeIsSaved(currentUid, SavedItemEntityType.EVENT, eventId).collect { result ->
                if (result is DomainResult.Success) _uiState.update { it.copy(isSaved = result.value) }
            }
        }
    }

    private fun toggleSave() {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(transientMessage = "Sign in to save events.") }
            return
        }
        if (uiState.value.isSavePending) return
        val wasSaved = uiState.value.isSaved
        _uiState.update { it.copy(isSaved = !wasSaved, isSavePending = true) }
        viewModelScope.launch {
            val result = if (wasSaved) {
                savedItemRepository.unsaveItem(currentUid, SavedItemEntityType.EVENT, eventId)
            } else {
                savedItemRepository.saveItem(currentUid, SavedItemEntityType.EVENT, eventId)
            }
            _uiState.update { it.copy(isSavePending = false) }
            when (result) {
                is DomainResult.Success -> {
                    analyticsLogger.logEvent("content_saved", mapOf("content_type" to "event"))
                    recordEngagement(if (wasSaved) EngagementActionType.UNSAVE else EngagementActionType.SAVE)
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSaved = wasSaved, transientMessage = "Couldn't update — try again.")
                }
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
            val result = reportRepository.createReport(
                currentUid, ReportEntityType.EVENT, eventId, reason, sheet.details.trim().ifBlank { null },
            )
            _uiState.update { current ->
                val latest = current.reportSheet ?: return@update current
                when (result) {
                    is DomainResult.Success -> {
                        lastReportSubmittedAt = clock.instant()
                        recordEngagement(EngagementActionType.REPORT_SUBMITTED)
                        current.copy(reportSheet = latest.copy(isSubmitting = false, didSubmit = true))
                    }
                    is DomainResult.Failure -> current.copy(
                        reportSheet = latest.copy(isSubmitting = false, errorMessage = "Couldn't submit your report. Try again."),
                    )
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
        val key = "detailview_${uid ?: "anon"}_event_${eventId}_$hourBucket"
        recordEngagement(EngagementActionType.DETAIL_VIEW, idempotencyKey = key)
    }

    private fun recordEngagement(actionType: EngagementActionType, idempotencyKey: String? = null) {
        val event = uiState.value.event
        viewModelScope.launch {
            // Fire-and-forget: a failure here never surfaces to the user or
            // blocks the accompanying Android action (`ENGAGEMENT_ANALYTICS.md`).
            engagementRepository.recordEngagement(
                SavedItemEntityType.EVENT, eventId, actionType, event?.businessId, idempotencyKey,
            )
        }
    }

    private companion object {
        const val SIMILAR_LIMIT = 5
        const val DEFAULT_RADIUS_MILES = 25
        val REPORT_COOLDOWN: Duration = Duration.ofMinutes(1)
    }
}
