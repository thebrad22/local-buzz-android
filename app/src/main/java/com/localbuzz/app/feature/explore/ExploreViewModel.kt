package com.localbuzz.app.feature.explore

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class ExploreViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    fun onAction(action: ExploreUiAction) {
        when (action) {
            is ExploreUiAction.SearchQueryChanged -> _uiState.update { it.copy(searchQuery = action.value) }
            is ExploreUiAction.QuickFilterToggled -> toggleQuickFilter(action.id)
            is ExploreUiAction.ViewModeChanged -> _uiState.update { it.copy(viewMode = action.mode) }
            is ExploreUiAction.SortOptionSelected ->
                _uiState.update { it.copy(sortOption = action.option, isSortMenuOpen = false) }
            ExploreUiAction.OpenFiltersSheet -> _uiState.update { it.copy(isFiltersSheetOpen = true) }
            ExploreUiAction.DismissFiltersSheet -> _uiState.update { it.copy(isFiltersSheetOpen = false) }
            ExploreUiAction.OpenSortMenu -> _uiState.update { it.copy(isSortMenuOpen = true) }
            ExploreUiAction.DismissSortMenu -> _uiState.update { it.copy(isSortMenuOpen = false) }
        }
    }

    private fun toggleQuickFilter(id: String) {
        _uiState.update { state ->
            val updated = if (state.quickFilterIds.contains(id)) {
                state.quickFilterIds - id
            } else {
                state.quickFilterIds + id
            }
            state.copy(quickFilterIds = updated)
        }
    }
}
