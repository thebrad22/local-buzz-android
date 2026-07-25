package com.localbuzz.app.feature.business.analytics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.feature.business.BusinessManagementRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * Basic analytics cards: aggregate views/saves/directions/ticket-opens per
 * event/special over the last 30 days (APP_SPEC.md §4.5). Reads only —
 * never lets the client write/adjust a total (`analyticsDaily` is Cloud-
 * Function-write-only; see `ENGAGEMENT_ANALYTICS.md`). Never surfaces a
 * user identity, only aggregate counters.
 */
@HiltViewModel
class BusinessAnalyticsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val clock: Clock,
) : ViewModel() {

    private val businessId: String = savedStateHandle.toRoute<BusinessManagementRoutes.BusinessAnalytics>().businessId

    private val _uiState = MutableStateFlow(BusinessAnalyticsUiState())
    val uiState: StateFlow<BusinessAnalyticsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: BusinessAnalyticsAction) {
        when (action) {
            BusinessAnalyticsAction.Retry -> load()
        }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val events = businessManagementRepository.getEventsForBusiness(
                businessId, setOf(EventStatus.PUBLISHED, EventStatus.DRAFT, EventStatus.EXPIRED, EventStatus.UNPUBLISHED),
            )
            val specials = businessManagementRepository.getSpecialsForBusiness(
                businessId, setOf(SpecialStatus.PUBLISHED, SpecialStatus.DRAFT, SpecialStatus.EXPIRED, SpecialStatus.UNPUBLISHED),
            )
            if (events is DomainResult.Failure && specials is DomainResult.Failure) {
                _uiState.update { it.copy(isLoading = false, error = events.error) }
                return@launch
            }

            val eventRows = (events as? DomainResult.Success)?.value.orEmpty()
            val specialRows = (specials as? DomainResult.Success)?.value.orEmpty()
            val now = clock.instant()

            val rows = coroutineScope {
                val eventDeferred = eventRows.map { event ->
                    async {
                        val summary = (businessManagementRepository.getContentAnalytics("event", event.id, now) as? DomainResult.Success)?.value
                        AnalyticsRow(AnalyticsEntityType.EVENT, event.id, event.title, summary)
                    }
                }
                val specialDeferred = specialRows.map { special ->
                    async {
                        val summary = (businessManagementRepository.getContentAnalytics("special", special.id, now) as? DomainResult.Success)?.value
                        AnalyticsRow(AnalyticsEntityType.SPECIAL, special.id, special.title, summary)
                    }
                }
                (eventDeferred + specialDeferred).awaitAll()
            }

            _uiState.update { it.copy(isLoading = false, rows = rows) }
        }
    }
}
