package com.localbuzz.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * No real event/business data yet — sections render skeleton/empty states
 * only (APP_SPEC.md §4.1). Real Firestore-backed recommendations arrive in
 * the Home discovery feed phase.
 */
@HiltViewModel
class HomeViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onAction(action: HomeUiAction) {
        when (action) {
            is HomeUiAction.CategoryToggled -> toggleCategory(action.category)
            HomeUiAction.Refresh -> refresh()
        }
    }

    private fun toggleCategory(category: com.localbuzz.app.core.model.Category) {
        _uiState.update { state ->
            val updated = if (state.selectedCategories.contains(category)) {
                state.selectedCategories - category
            } else {
                state.selectedCategories + category
            }
            state.copy(selectedCategories = updated)
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            delay(REFRESH_DELAY_MS)
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    private companion object {
        const val REFRESH_DELAY_MS = 600L
    }
}
