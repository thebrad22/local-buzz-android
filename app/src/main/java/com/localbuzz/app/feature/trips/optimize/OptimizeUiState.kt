package com.localbuzz.app.feature.trips.optimize

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.usecase.trips.TripOptimizationProposal

data class OptimizeUiState(
    val isLoading: Boolean = true,
    val trip: Trip? = null,
    val itemsById: Map<String, TripItem> = emptyMap(),
    val proposal: TripOptimizationProposal? = null,
    val isApplying: Boolean = false,
    val didApply: Boolean = false,
    val canUndo: Boolean = false,
    val didUndo: Boolean = false,
    val error: DomainError? = null,
    val transientMessage: String? = null,
)

sealed interface OptimizeUiAction {
    data object Accept : OptimizeUiAction
    data object Undo : OptimizeUiAction
    data object Retry : OptimizeUiAction
    data object TransientMessageShown : OptimizeUiAction
}
