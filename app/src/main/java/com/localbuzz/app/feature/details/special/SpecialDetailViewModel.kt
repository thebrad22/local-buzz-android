package com.localbuzz.app.feature.details.special

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.core.navigation.SpecialDetailRoute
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
import com.localbuzz.app.domain.repository.SpecialRepository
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
class SpecialDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val specialRepository: SpecialRepository,
    private val businessRepository: BusinessRepository,
    private val savedItemRepository: SavedItemRepository,
    private val reportRepository: ReportRepository,
    private val engagementRepository: EngagementRepository,
    private val authRepository: AuthRepository,
    private val homeLocationStore: HomeLocationStore,
    private val analyticsLogger: AnalyticsLogger,
    private val clock: Clock,
) : ViewModel() {

    private val specialId: String = savedStateHandle.toRoute<SpecialDetailRoute>().specialId
    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(SpecialDetailUiState())
    val uiState: StateFlow<SpecialDetailUiState> = _uiState.asStateFlow()

    private var lastReportSubmittedAt: Instant? = null

    init {
        observeSpecial()
        observeSavedState()
        analyticsLogger.logEvent("special_detail_viewed")
        recordDetailViewEngagement()
    }

    fun onAction(action: SpecialDetailAction) {
        when (action) {
            SpecialDetailAction.Back -> Unit
            SpecialDetailAction.ToggleSave -> toggleSave()
            SpecialDetailAction.Share -> recordEngagement(EngagementActionType.SHARE)
            SpecialDetailAction.CopyCoupon -> {
                recordEngagement(EngagementActionType.COUPON_COPY)
                _uiState.update { it.copy(couponCopiedMessage = "Code copied") }
            }
            SpecialDetailAction.OpenOffer -> recordEngagement(EngagementActionType.OFFER_OPEN)
            SpecialDetailAction.OpenDirections -> recordEngagement(EngagementActionType.DIRECTIONS)
            SpecialDetailAction.OpenBusiness -> Unit
            is SpecialDetailAction.OpenSimilarSpecial -> analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "special"))
            SpecialDetailAction.OpenReportSheet -> _uiState.update {
                it.copy(reportSheet = ReportSheetState(entityType = ReportEntityType.SPECIAL, entityId = specialId, cooldownActive = isReportOnCooldown()))
            }
            SpecialDetailAction.DismissReportSheet -> _uiState.update { it.copy(reportSheet = null) }
            is SpecialDetailAction.ReportReasonSelected -> _uiState.update {
                it.copy(reportSheet = it.reportSheet?.copy(selectedReason = action.reason, errorMessage = null))
            }
            is SpecialDetailAction.ReportDetailsChanged -> _uiState.update { it.copy(reportSheet = it.reportSheet?.copy(details = action.value)) }
            SpecialDetailAction.SubmitReport -> submitReport()
            SpecialDetailAction.Retry -> observeSpecial()
            SpecialDetailAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
            SpecialDetailAction.CouponCopiedMessageShown -> _uiState.update { it.copy(couponCopiedMessage = null) }
        }
    }

    private fun observeSpecial() {
        _uiState.update { it.copy(isLoading = it.special == null, error = null) }
        viewModelScope.launch {
            specialRepository.observeSpecial(specialId).collect { result ->
                when (result) {
                    is DomainResult.Success -> {
                        val special = result.value.value
                        _uiState.update {
                            it.copy(isLoading = false, special = special, error = null, isShowingCachedData = result.value.isFromCache)
                        }
                        loadBusiness(special.businessId)
                        loadDistance(special.geo?.latitude, special.geo?.longitude)
                        loadSimilarSpecials()
                    }
                    is DomainResult.Failure -> _uiState.update { current ->
                        if (current.special != null) current else current.copy(isLoading = false, error = result.error)
                    }
                }
            }
        }
    }

    private suspend fun loadBusiness(businessId: String) {
        when (val result = businessRepository.getBusiness(businessId)) {
            is DomainResult.Success -> _uiState.update { it.copy(business = result.value) }
            is DomainResult.Failure -> _uiState.update { it.copy(business = null) }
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

    private fun loadSimilarSpecials() {
        viewModelScope.launch {
            _uiState.update { it.copy(similarSpecials = SimilarContentState.Loading) }
            val special = uiState.value.special ?: return@launch
            val center = homeLocationStore.loadActiveLocation()?.geo ?: special.geo
            if (center == null) {
                _uiState.update { it.copy(similarSpecials = SimilarContentState.Unavailable) }
                return@launch
            }
            val radius = (homeLocationStore.loadActiveRadiusMiles() ?: DEFAULT_RADIUS_MILES).toDouble()
            when (val result = specialRepository.getSimilarSpecials(specialId, center.latitude, center.longitude, radius, SIMILAR_LIMIT)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(similarSpecials = if (result.value.isEmpty()) SimilarContentState.Unavailable else SimilarContentState.Content(result.value))
                }
                is DomainResult.Failure -> _uiState.update { it.copy(similarSpecials = SimilarContentState.Unavailable) }
            }
        }
    }

    private fun observeSavedState() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            savedItemRepository.observeIsSaved(currentUid, SavedItemEntityType.SPECIAL, specialId).collect { result ->
                if (result is DomainResult.Success) _uiState.update { it.copy(isSaved = result.value) }
            }
        }
    }

    private fun toggleSave() {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(transientMessage = "Sign in to save specials.") }
            return
        }
        if (uiState.value.isSavePending) return
        val wasSaved = uiState.value.isSaved
        _uiState.update { it.copy(isSaved = !wasSaved, isSavePending = true) }
        viewModelScope.launch {
            val result = if (wasSaved) {
                savedItemRepository.unsaveItem(currentUid, SavedItemEntityType.SPECIAL, specialId)
            } else {
                savedItemRepository.saveItem(currentUid, SavedItemEntityType.SPECIAL, specialId)
            }
            _uiState.update { it.copy(isSavePending = false) }
            when (result) {
                is DomainResult.Success -> {
                    analyticsLogger.logEvent("content_saved", mapOf("content_type" to "special"))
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
            val result = reportRepository.createReport(currentUid, ReportEntityType.SPECIAL, specialId, reason, sheet.details.trim().ifBlank { null })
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
        recordEngagement(EngagementActionType.DETAIL_VIEW, idempotencyKey = "detailview_${uid ?: "anon"}_special_${specialId}_$hourBucket")
    }

    private fun recordEngagement(actionType: EngagementActionType, idempotencyKey: String? = null) {
        val special = uiState.value.special
        viewModelScope.launch {
            engagementRepository.recordEngagement(SavedItemEntityType.SPECIAL, specialId, actionType, special?.businessId, idempotencyKey)
        }
    }

    private companion object {
        const val SIMILAR_LIMIT = 5
        const val DEFAULT_RADIUS_MILES = 25
        val REPORT_COOLDOWN: Duration = Duration.ofMinutes(1)
    }
}
