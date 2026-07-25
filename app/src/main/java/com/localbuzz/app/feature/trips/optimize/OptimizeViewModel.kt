package com.localbuzz.app.feature.trips.optimize

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.ApplyOptimizationProposalUseCase
import com.localbuzz.app.domain.usecase.trips.BasicItineraryOptimizer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Preview-then-accept flow for "Basic Optimization" — nothing is written until [OptimizeUiAction.Accept] (`APP_SPEC.md`: explicit Accept/Discard, never silently applied), and [OptimizeUiAction.Undo] reverses a just-applied proposal. */
@HiltViewModel
class OptimizeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
    private val optimizer: BasicItineraryOptimizer,
    private val applyOptimizationProposalUseCase: ApplyOptimizationProposalUseCase,
) : ViewModel() {

    private val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }

    private val _uiState = MutableStateFlow(OptimizeUiState())
    val uiState: StateFlow<OptimizeUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: OptimizeUiAction) {
        when (action) {
            OptimizeUiAction.Accept -> accept()
            OptimizeUiAction.Undo -> undo()
            OptimizeUiAction.Retry -> load()
            OptimizeUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val tripResult = tripRepository.getTrip(tripId)
            val trip = (tripResult as? DomainResult.Success)?.value
            if (trip == null) {
                _uiState.update { it.copy(isLoading = false, error = (tripResult as? DomainResult.Failure)?.error) }
                return@launch
            }
            val items = (tripRepository.getTripItems(tripId) as? DomainResult.Success)?.value.orEmpty()
            val proposal = optimizer.generateProposal(trip, items)
            _uiState.update {
                it.copy(isLoading = false, trip = trip, itemsById = items.associateBy { item -> item.id }, proposal = proposal, error = null)
            }
        }
    }

    private fun accept() {
        val proposal = uiState.value.proposal ?: return
        if (proposal.isEmpty) return
        _uiState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            when (applyOptimizationProposalUseCase.apply(proposal)) {
                is DomainResult.Success -> _uiState.update { it.copy(isApplying = false, didApply = true, canUndo = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isApplying = false, transientMessage = "Couldn't apply the proposal — try again.") }
            }
        }
    }

    private fun undo() {
        val proposal = uiState.value.proposal ?: return
        _uiState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            when (applyOptimizationProposalUseCase.undo(proposal)) {
                is DomainResult.Success -> _uiState.update { it.copy(isApplying = false, didUndo = true, canUndo = false) }
                is DomainResult.Failure -> _uiState.update { it.copy(isApplying = false, transientMessage = "Couldn't undo — try again.") }
            }
        }
    }
}
