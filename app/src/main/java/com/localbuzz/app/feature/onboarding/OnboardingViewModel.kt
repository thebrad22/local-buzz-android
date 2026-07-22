package com.localbuzz.app.feature.onboarding

import androidx.lifecycle.ViewModel
import com.localbuzz.app.core.model.Category
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * Scoped to the onboarding nav graph's back stack entry (shared across all 7
 * step screens — see [com.localbuzz.app.feature.onboarding.onboardingGraph]),
 * so step data survives back/forward navigation within the flow. No
 * persistence yet: this is in-memory only until the Firestore profile chunk
 * writes it to `privateProfiles`/`publicProfiles`.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onAction(action: OnboardingUiAction) {
        when (action) {
            is OnboardingUiAction.DisplayNameChanged -> _uiState.update { it.copy(displayName = action.value) }
            OnboardingUiAction.PhotoPlaceholderSelected ->
                _uiState.update { it.copy(hasSelectedPhoto = !it.hasSelectedPhoto) }
            is OnboardingUiAction.LocationQueryChanged ->
                _uiState.update { it.copy(locationQuery = action.value) }
            is OnboardingUiAction.SearchRadiusChanged ->
                _uiState.update { it.copy(searchRadiusMiles = action.miles) }
            is OnboardingUiAction.InterestToggled -> toggleInterest(action.category)
            is OnboardingUiAction.BioChanged -> _uiState.update { it.copy(bio = action.value) }
            is OnboardingUiAction.NotificationsToggled ->
                _uiState.update { it.copy(notificationsEnabled = action.enabled) }
            OnboardingUiAction.Continue -> moveToStep(offset = 1)
            OnboardingUiAction.Back -> moveToStep(offset = -1)
        }
    }

    private fun toggleInterest(category: Category) {
        _uiState.update { state ->
            val updated = if (state.selectedInterests.contains(category)) {
                state.selectedInterests - category
            } else {
                state.selectedInterests + category
            }
            state.copy(selectedInterests = updated)
        }
    }

    private fun moveToStep(offset: Int) {
        _uiState.update { state ->
            val steps = OnboardingStep.entries
            val newIndex = (state.currentStep.index + offset).coerceIn(0, steps.lastIndex)
            state.copy(currentStep = steps[newIndex])
        }
    }
}
