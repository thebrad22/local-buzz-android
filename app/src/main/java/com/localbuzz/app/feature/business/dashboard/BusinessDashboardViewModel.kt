package com.localbuzz.app.feature.business.dashboard

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.usecase.business.ProfileCompleteness
import com.localbuzz.app.feature.business.BusinessManagementRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class BusinessDashboardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val businessId: String = savedStateHandle.toRoute<BusinessManagementRoutes.BusinessDashboard>().businessId

    private val _uiState = MutableStateFlow(BusinessDashboardUiState())
    val uiState: StateFlow<BusinessDashboardUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: BusinessDashboardAction) {
        when (action) {
            BusinessDashboardAction.Retry -> load()
            is BusinessDashboardAction.SelectTab -> {
                _uiState.update { it.copy(selectedTab = action.tab) }
                loadContent(action.tab)
            }
            is BusinessDashboardAction.PublishEvent -> runContentAction { businessManagementRepository.publishEvent(action.eventId) }
            is BusinessDashboardAction.UnpublishEvent -> runContentAction { businessManagementRepository.unpublishEvent(action.eventId) }
            is BusinessDashboardAction.DeleteEvent -> runContentAction { businessManagementRepository.softDeleteEvent(action.eventId) }
            is BusinessDashboardAction.DuplicateEvent -> runContentAction {
                businessManagementRepository.duplicateEvent(UUID.randomUUID().toString(), authRepository.currentUser()?.uid.orEmpty(), action.event)
            }
            is BusinessDashboardAction.PublishSpecial -> runContentAction { businessManagementRepository.publishSpecial(action.specialId) }
            is BusinessDashboardAction.UnpublishSpecial -> runContentAction { businessManagementRepository.unpublishSpecial(action.specialId) }
            is BusinessDashboardAction.DeleteSpecial -> runContentAction { businessManagementRepository.softDeleteSpecial(action.specialId) }
            is BusinessDashboardAction.DuplicateSpecial -> runContentAction {
                businessManagementRepository.duplicateSpecial(UUID.randomUUID().toString(), action.special)
            }
            BusinessDashboardAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = businessRepository.getBusiness(businessId)) {
                is DomainResult.Success -> {
                    val business = result.value
                    _uiState.update {
                        it.copy(isLoading = false, business = business, error = null, profileCompleteness = ProfileCompleteness.calculate(business))
                    }
                    loadContent(_uiState.value.selectedTab)
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private fun loadContent(tab: ContentTab) {
        val eventStatuses = statusesForEvents(tab)
        val specialStatuses = statusesForSpecials(tab)
        _uiState.update { it.copy(isContentLoading = true) }
        viewModelScope.launch {
            val events = businessManagementRepository.getEventsForBusiness(businessId, eventStatuses)
            val specials = businessManagementRepository.getSpecialsForBusiness(businessId, specialStatuses)
            _uiState.update {
                it.copy(
                    isContentLoading = false,
                    events = (events as? DomainResult.Success)?.value.orEmpty(),
                    specials = (specials as? DomainResult.Success)?.value.orEmpty(),
                )
            }
        }
    }

    private fun statusesForEvents(tab: ContentTab): Set<EventStatus> = when (tab) {
        ContentTab.DRAFT -> setOf(EventStatus.DRAFT)
        ContentTab.PUBLISHED -> setOf(EventStatus.PUBLISHED)
        ContentTab.EXPIRED -> setOf(EventStatus.EXPIRED, EventStatus.CANCELLED, EventStatus.UNPUBLISHED, EventStatus.REMOVED)
    }

    private fun statusesForSpecials(tab: ContentTab): Set<SpecialStatus> = when (tab) {
        ContentTab.DRAFT -> setOf(SpecialStatus.DRAFT)
        ContentTab.PUBLISHED -> setOf(SpecialStatus.PUBLISHED)
        ContentTab.EXPIRED -> setOf(SpecialStatus.EXPIRED, SpecialStatus.UNPUBLISHED, SpecialStatus.REMOVED)
    }

    private fun runContentAction(block: suspend () -> DomainResult<*>) {
        viewModelScope.launch {
            when (block()) {
                is DomainResult.Success -> loadContent(_uiState.value.selectedTab)
                is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't complete that action — try again.") }
            }
        }
    }
}
