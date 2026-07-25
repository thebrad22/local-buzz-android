package com.localbuzz.app.feature.trips.optimization.proposal

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.usecase.trips.optimization.AppliedGeminiOptimization
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationProposal

data class GeminiOptimizeProposalUiState(
    val tripId: String,
    val isLoading: Boolean = true,
    val itemsById: Map<String, TripItem> = emptyMap(),
    val proposal: GeminiTripOptimizationProposal? = null,
    val error: DomainError? = null,
    /** Defaults to every applicable change selected — "Apply All" is just applying the default selection; "Select Changes" toggles individual entries via [GeminiOptimizeProposalUiAction.ToggleChangeSelection]. */
    val selectedChangeItemIds: Set<String> = emptySet(),
    val isApplying: Boolean = false,
    val appliedResult: AppliedGeminiOptimization? = null,
    val didApply: Boolean = false,
    val didUndo: Boolean = false,
    val isStale: Boolean = false,
    val transientMessage: String? = null,
) {
    val canUndo: Boolean get() = didApply && !didUndo && appliedResult?.isEmpty == false
}

sealed interface GeminiOptimizeProposalUiAction {
    data class ToggleChangeSelection(val itemId: String) : GeminiOptimizeProposalUiAction
    data object SelectAll : GeminiOptimizeProposalUiAction
    data object DeselectAll : GeminiOptimizeProposalUiAction
    data object Apply : GeminiOptimizeProposalUiAction
    data object Undo : GeminiOptimizeProposalUiAction
    data object Retry : GeminiOptimizeProposalUiAction
    data object TransientMessageShown : GeminiOptimizeProposalUiAction
}
