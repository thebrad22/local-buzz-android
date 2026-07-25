package com.localbuzz.app.feature.trips.optimization.preferences

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences
import com.localbuzz.app.feature.trips.optimization.GeminiOptimizePreferencesRoute
import com.localbuzz.app.feature.trips.optimization.GeminiOptimizeProposalRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Prefills pace/transport mode from the trip's own saved values (matching Basic Optimization's `InputsSummaryCard`) — every other preference starts at a sensible, non-private default (`GEMINI_ITINERARY_OPTIMIZATION.md`: "Do not ask for unnecessary private information"). */
@HiltViewModel
class GeminiOptimizePreferencesViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
) : ViewModel() {

    private val tripId: String = savedStateHandle.toRoute<GeminiOptimizePreferencesRoute>().tripId

    private val _uiState = MutableStateFlow(GeminiOptimizePreferencesUiState(tripId = tripId))
    val uiState: StateFlow<GeminiOptimizePreferencesUiState> = _uiState.asStateFlow()

    init {
        loadTripDefaults()
    }

    fun onAction(action: GeminiOptimizePreferencesUiAction) {
        when (action) {
            is GeminiOptimizePreferencesUiAction.SetPace -> updatePreferences { it.copy(pace = action.pace) }
            is GeminiOptimizePreferencesUiAction.SetTransportMode -> updatePreferences { it.copy(transportMode = action.mode) }
            is GeminiOptimizePreferencesUiAction.SetMaxActivitiesPerDay -> updatePreferences { it.copy(maximumActivitiesPerDay = action.value) }
            is GeminiOptimizePreferencesUiAction.SetMinimizeTravel -> updatePreferences { it.copy(minimizeTravel = action.enabled) }
            is GeminiOptimizePreferencesUiAction.ToggleInterest -> updatePreferences { prefs ->
                val current = prefs.prioritizeInterests.toMutableSet()
                if (!current.add(action.interestId)) current.remove(action.interestId)
                prefs.copy(prioritizeInterests = current.toList())
            }
            is GeminiOptimizePreferencesUiAction.SetBudgetSensitivity -> updatePreferences { it.copy(budgetSensitivity = action.value) }
            is GeminiOptimizePreferencesUiAction.SetStartDayPreference -> updatePreferences { it.copy(startDayPreference = action.value) }
            is GeminiOptimizePreferencesUiAction.SetEndDayPreference -> updatePreferences { it.copy(endDayPreference = action.value) }
            is GeminiOptimizePreferencesUiAction.SetMealSpacingPreference -> updatePreferences { it.copy(mealSpacingPreference = action.value) }
            is GeminiOptimizePreferencesUiAction.SetAdditionalConstraints -> updatePreferences {
                it.copy(additionalSafeConstraints = action.text.take(TripOptimizationPreferences.MAX_ADDITIONAL_CONSTRAINTS_LENGTH))
            }
            GeminiOptimizePreferencesUiAction.Retry -> loadTripDefaults()
        }
    }

    /** The preferences step's own output — the Proposal screen re-derives its request entirely from these route args, never from any shared in-memory state. */
    fun buildProposalRoute(): GeminiOptimizeProposalRoute {
        val prefs = uiState.value.preferences
        return GeminiOptimizeProposalRoute(
            tripId = tripId,
            pace = prefs.pace.value,
            transportMode = prefs.transportMode.value,
            maximumActivitiesPerDay = prefs.maximumActivitiesPerDay,
            minimizeTravel = prefs.minimizeTravel,
            prioritizeInterests = prefs.prioritizeInterests,
            budgetSensitivity = prefs.budgetSensitivity?.value,
            startDayPreference = prefs.startDayPreference.value,
            endDayPreference = prefs.endDayPreference.value,
            mealSpacingPreference = prefs.mealSpacingPreference.value,
            additionalSafeConstraints = prefs.additionalSafeConstraints,
        )
    }

    private fun updatePreferences(transform: (TripOptimizationPreferences) -> TripOptimizationPreferences) {
        _uiState.update { it.copy(preferences = transform(it.preferences)) }
    }

    private fun loadTripDefaults() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = tripRepository.getTrip(tripId)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        preferences = it.preferences.copy(pace = result.value.pace, transportMode = result.value.transportMode),
                    )
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }
}
