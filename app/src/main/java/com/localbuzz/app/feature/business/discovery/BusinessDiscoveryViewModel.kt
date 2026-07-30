package com.localbuzz.app.feature.business.discovery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs every screen in this flow (Setup/Results/Detail) — scoped to
 * [BusinessDiscoverySetupRoute]'s own back-stack entry and shared across
 * the other two routes, same pattern as [com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryViewModel].
 *
 * Unlike that ViewModel, there's no trip to load and no "save" write —
 * turning a candidate into a real business is a navigation-only "claim"
 * action (see [com.localbuzz.app.feature.business.register.RegisterBusinessViewModel]'s
 * prefill constructor params), so this ViewModel never mutates Firestore
 * itself.
 *
 * Constructor-injects the concrete [ExternalBusinessDiscoveryRepositoryImpl]
 * rather than its interface, matching [com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryViewModel]'s
 * own precedent (no `@Binds` registration needed for a single call site).
 *
 * [BusinessDiscoverySearchPhase] progression is a client-side, elapsed-time
 * heuristic, not real backend progress — `discoverExternalBusinesses` is
 * one atomic callable, not a streaming API. Advancing through named phases
 * on a timer (cancelled the instant a real response arrives) is honest
 * about *what kind* of work is happening without claiming a percentage it
 * doesn't have.
 */
@HiltViewModel
class BusinessDiscoveryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val discoveryRepository: ExternalBusinessDiscoveryRepositoryImpl,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BusinessDiscoveryUiState(
            destinationLabel = requireNotNull(savedStateHandle.get<String>("destinationLabel")) { "destinationLabel is required" },
            destinationGeo = GeoLocation(
                latitude = requireNotNull(savedStateHandle.get<Double>("latitude")) { "latitude is required" },
                longitude = requireNotNull(savedStateHandle.get<Double>("longitude")) { "longitude is required" },
            ),
            radiusMiles = savedStateHandle.get<Double>("radiusMiles") ?: 25.0,
        ),
    )
    val uiState: StateFlow<BusinessDiscoveryUiState> = _uiState.asStateFlow()

    fun onAction(action: BusinessDiscoveryUiAction) {
        when (action) {
            BusinessDiscoveryUiAction.Search -> search()
            is BusinessDiscoveryUiAction.ToggleCategory -> _uiState.update {
                val current = it.selectedCategories
                it.copy(selectedCategories = if (action.category in current) current - action.category else current + action.category)
            }
            is BusinessDiscoveryUiAction.SetRadiusMiles -> _uiState.update { it.copy(radiusMiles = action.value) }
            BusinessDiscoveryUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun search() {
        val state = uiState.value
        val destGeo = state.destinationGeo ?: return
        if (!state.canSearch || state.isSearching) return

        _uiState.update { it.copy(searchPhase = BusinessDiscoverySearchPhase.CHECKING_CACHE, searchError = null) }
        viewModelScope.launch {
            val phaseJob = launch {
                delay(CACHE_PHASE_MS)
                advancePhase(BusinessDiscoverySearchPhase.SEARCHING_SOURCES)
                delay(SEARCH_PHASE_MS)
                advancePhase(BusinessDiscoverySearchPhase.STRUCTURING_DETAILS)
                delay(STRUCTURING_PHASE_MS)
                advancePhase(BusinessDiscoverySearchPhase.VALIDATING_RESULTS)
            }

            val request = BusinessDiscoverySearchRequest(
                destinationLabel = state.destinationLabel,
                destinationGeo = destGeo,
                categories = state.selectedCategories.toList(),
                radiusMiles = state.radiusMiles,
            )
            val result = discoveryRepository.searchBusinesses(request)
            phaseJob.cancel()

            when (result) {
                is DomainResult.Success -> {
                    val searchResult = result.value
                    _uiState.update {
                        it.copy(
                            searchPhase = null,
                            hasSearched = true,
                            resultStatus = searchResult.status,
                            resultMessage = searchResult.message,
                            candidates = searchResult.candidates,
                            quota = searchResult.quota,
                            backendAvailable = true,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(
                        searchPhase = null,
                        hasSearched = true,
                        searchError = result.error,
                        candidates = emptyList(),
                    )
                }
            }
        }
    }

    private fun advancePhase(phase: BusinessDiscoverySearchPhase) {
        _uiState.update { if (it.isSearching) it.copy(searchPhase = phase) else it }
    }

    private companion object {
        const val CACHE_PHASE_MS = 600L
        const val SEARCH_PHASE_MS = 1800L
        const val STRUCTURING_PHASE_MS = 1600L
    }
}
