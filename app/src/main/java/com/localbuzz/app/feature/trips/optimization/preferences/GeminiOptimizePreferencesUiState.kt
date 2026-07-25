package com.localbuzz.app.feature.trips.optimization.preferences

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.usecase.trips.optimization.BudgetSensitivity
import com.localbuzz.app.domain.usecase.trips.optimization.DayEdgePreference
import com.localbuzz.app.domain.usecase.trips.optimization.MealSpacingPreference
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences

data class GeminiOptimizePreferencesUiState(
    val tripId: String,
    val isLoading: Boolean = true,
    val error: DomainError? = null,
    val preferences: TripOptimizationPreferences = TripOptimizationPreferences(
        pace = TripPace.BALANCED,
        transportMode = TransportMode.MIXED,
    ),
)

sealed interface GeminiOptimizePreferencesUiAction {
    data class SetPace(val pace: TripPace) : GeminiOptimizePreferencesUiAction
    data class SetTransportMode(val mode: TransportMode) : GeminiOptimizePreferencesUiAction
    data class SetMaxActivitiesPerDay(val value: Int?) : GeminiOptimizePreferencesUiAction
    data class SetMinimizeTravel(val enabled: Boolean) : GeminiOptimizePreferencesUiAction
    data class ToggleInterest(val interestId: String) : GeminiOptimizePreferencesUiAction
    data class SetBudgetSensitivity(val value: BudgetSensitivity?) : GeminiOptimizePreferencesUiAction
    data class SetStartDayPreference(val value: DayEdgePreference) : GeminiOptimizePreferencesUiAction
    data class SetEndDayPreference(val value: DayEdgePreference) : GeminiOptimizePreferencesUiAction
    data class SetMealSpacingPreference(val value: MealSpacingPreference) : GeminiOptimizePreferencesUiAction
    data class SetAdditionalConstraints(val text: String) : GeminiOptimizePreferencesUiAction
    data object Retry : GeminiOptimizePreferencesUiAction
}
