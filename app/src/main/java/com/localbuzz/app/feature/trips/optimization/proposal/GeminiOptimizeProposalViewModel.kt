package com.localbuzz.app.feature.trips.optimization.proposal

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.optimization.ApplyGeminiOptimizationProposalUseCase
import com.localbuzz.app.domain.usecase.trips.optimization.BudgetSensitivity
import com.localbuzz.app.domain.usecase.trips.optimization.DayEdgePreference
import com.localbuzz.app.domain.usecase.trips.optimization.GenerateGeminiOptimizationProposalUseCase
import com.localbuzz.app.domain.usecase.trips.optimization.MealSpacingPreference
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences
import com.localbuzz.app.feature.trips.optimization.GeminiOptimizeProposalRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Preview-then-accept flow — nothing is written until [GeminiOptimizeProposalUiAction.Apply]
 * (`GEMINI_ITINERARY_OPTIMIZATION.md`: explicit Accept, never silently
 * applied) and [GeminiOptimizeProposalUiAction.Undo] reverses a just-applied
 * proposal, mirroring Basic Optimization's own `OptimizeViewModel`.
 */
@HiltViewModel
class GeminiOptimizeProposalViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
    private val generateProposal: GenerateGeminiOptimizationProposalUseCase,
    private val applyProposal: ApplyGeminiOptimizationProposalUseCase,
) : ViewModel() {

    private val route: GeminiOptimizeProposalRoute = savedStateHandle.toRoute()
    private val tripId: String get() = route.tripId

    private val _uiState = MutableStateFlow(GeminiOptimizeProposalUiState(tripId = tripId))
    val uiState: StateFlow<GeminiOptimizeProposalUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: GeminiOptimizeProposalUiAction) {
        when (action) {
            is GeminiOptimizeProposalUiAction.ToggleChangeSelection -> _uiState.update {
                val current = it.selectedChangeItemIds.toMutableSet()
                if (!current.add(action.itemId)) current.remove(action.itemId)
                it.copy(selectedChangeItemIds = current)
            }
            GeminiOptimizeProposalUiAction.SelectAll -> _uiState.update {
                it.copy(selectedChangeItemIds = it.proposal?.applicableChanges.orEmpty().map { c -> c.itemId }.toSet())
            }
            GeminiOptimizeProposalUiAction.DeselectAll -> _uiState.update { it.copy(selectedChangeItemIds = emptySet()) }
            GeminiOptimizeProposalUiAction.Apply -> apply()
            GeminiOptimizeProposalUiAction.Undo -> undo()
            GeminiOptimizeProposalUiAction.Retry -> load()
            GeminiOptimizeProposalUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun preferencesFromRoute(): TripOptimizationPreferences = TripOptimizationPreferences(
        pace = TripPace.fromValue(route.pace),
        transportMode = TransportMode.fromValue(route.transportMode),
        maximumActivitiesPerDay = route.maximumActivitiesPerDay,
        minimizeTravel = route.minimizeTravel,
        prioritizeInterests = route.prioritizeInterests,
        budgetSensitivity = BudgetSensitivity.entries.firstOrNull { it.value == route.budgetSensitivity },
        startDayPreference = DayEdgePreference.fromValue(route.startDayPreference),
        endDayPreference = DayEdgePreference.fromValue(route.endDayPreference),
        mealSpacingPreference = MealSpacingPreference.fromValue(route.mealSpacingPreference),
        additionalSafeConstraints = route.additionalSafeConstraints,
    )

    private fun load() {
        _uiState.update {
            GeminiOptimizeProposalUiState(tripId = tripId, isLoading = true)
        }
        viewModelScope.launch {
            val itemsResult = tripRepository.getTripItems(tripId)
            val items = (itemsResult as? DomainResult.Success)?.value
            if (items == null) {
                _uiState.update { it.copy(isLoading = false, error = (itemsResult as? DomainResult.Failure)?.error) }
                return@launch
            }
            val clientItemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)
            when (val result = generateProposal(tripId, preferencesFromRoute(), clientItemsVersion)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        itemsById = items.associateBy { item -> item.id },
                        proposal = result.value,
                        selectedChangeItemIds = result.value.applicableChanges.map { c -> c.itemId }.toSet(),
                        error = null,
                    )
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private fun apply() {
        val proposal = uiState.value.proposal ?: return
        val selected = uiState.value.selectedChangeItemIds
        if (selected.isEmpty()) return
        _uiState.update { it.copy(isApplying = true, isStale = false) }
        viewModelScope.launch {
            when (val result = applyProposal.apply(proposal, selected)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(isApplying = false, didApply = true, appliedResult = result.value)
                }
                is DomainResult.Failure -> _uiState.update {
                    if (result.error is DomainError.Conflict) {
                        it.copy(isApplying = false, isStale = true)
                    } else {
                        it.copy(isApplying = false, transientMessage = "Couldn't apply these changes — try again.")
                    }
                }
            }
        }
    }

    private fun undo() {
        val proposal = uiState.value.proposal ?: return
        val applied = uiState.value.appliedResult ?: return
        _uiState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            when (applyProposal.undo(proposal, applied)) {
                is DomainResult.Success -> _uiState.update { it.copy(isApplying = false, didUndo = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isApplying = false, transientMessage = "Couldn't undo — try again.") }
            }
        }
    }
}
