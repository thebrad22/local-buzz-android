package com.localbuzz.app.feature.trips.create

import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace
import java.time.LocalDate

enum class CreateTripStep(val index: Int) {
    BASICS(0),
    DATES(1),
    INTERESTS(2),
    BUDGET(3),
    PACE(4),
    TRANSPORT(5),
    REVIEW(6),
    ;

    companion object {
        const val TOTAL_STEPS = 7
    }
}

enum class TravelerType(val id: String, val label: String) {
    SOLO("solo", "Solo"),
    COUPLE("couple", "Couple"),
    FAMILY("family", "Family"),
    FRIENDS("friends", "Friends"),
    BUSINESS("business", "Business"),
}

enum class BudgetLevel(val id: String, val label: String) {
    BUDGET("budget", "Budget"),
    MODERATE("moderate", "Moderate"),
    LUXURY("luxury", "Luxury"),
}

data class CreateTripUiState(
    val step: CreateTripStep = CreateTripStep.BASICS,
    val name: String = "",
    val destinationQuery: String = "",
    val destinationResults: List<LocationSelection> = emptyList(),
    val isSearchingDestination: Boolean = false,
    val selectedDestination: LocationSelection? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val selectedInterests: Set<String> = emptySet(),
    val travelerType: TravelerType? = null,
    val budget: BudgetLevel? = null,
    val pace: TripPace = TripPace.BALANCED,
    val transportMode: TransportMode = TransportMode.MIXED,
    val fieldErrors: Map<String, String> = emptyMap(),
    val isSubmitting: Boolean = false,
    val submitError: String? = null,
    val createdTripId: String? = null,
) {
    val canGoBack: Boolean get() = step.index > 0
}

sealed interface CreateTripUiAction {
    data object NextStep : CreateTripUiAction
    data object PreviousStep : CreateTripUiAction
    data class NameChanged(val value: String) : CreateTripUiAction
    data class DestinationQueryChanged(val value: String) : CreateTripUiAction
    data object SearchDestination : CreateTripUiAction
    data class DestinationSelected(val selection: LocationSelection) : CreateTripUiAction
    data class StartDateChanged(val value: LocalDate) : CreateTripUiAction
    data class EndDateChanged(val value: LocalDate) : CreateTripUiAction
    data class InterestToggled(val id: String) : CreateTripUiAction
    data class TravelerTypeChanged(val value: TravelerType) : CreateTripUiAction
    data class BudgetChanged(val value: BudgetLevel) : CreateTripUiAction
    data class PaceChanged(val value: TripPace) : CreateTripUiAction
    data class TransportModeChanged(val value: TransportMode) : CreateTripUiAction
    data object Submit : CreateTripUiAction
    data object SubmitErrorShown : CreateTripUiAction
}
