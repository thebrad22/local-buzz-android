package com.localbuzz.app.feature.trips

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Trip

enum class TripsTab(val label: String) {
    UPCOMING("Upcoming"),
    PAST("Past"),
    ARCHIVED("Archived"),
}

/** Per-card summary derived from a one-shot item fetch (`TripRepository.getTripItems`) — see `TripsViewModel` doc comment for why this isn't a live listener per card. */
data class TripCardUiModel(
    val trip: Trip,
    val itemCount: Int,
    val plannedDayCount: Int,
    val totalDayCount: Int,
    val nextActivityLabel: String?,
    val hasConflict: Boolean,
    val isFromCache: Boolean,
)

data class TripsUiState(
    val selectedTab: TripsTab = TripsTab.UPCOMING,
    val isLoading: Boolean = true,
    val upcoming: List<TripCardUiModel> = emptyList(),
    val past: List<TripCardUiModel> = emptyList(),
    val archived: List<TripCardUiModel> = emptyList(),
    val isOffline: Boolean = false,
    val error: DomainError? = null,
    val isSignedOut: Boolean = false,
) {
    val currentTabTrips: List<TripCardUiModel>
        get() = when (selectedTab) {
            TripsTab.UPCOMING -> upcoming
            TripsTab.PAST -> past
            TripsTab.ARCHIVED -> archived
        }
}

sealed interface TripsUiAction {
    data class TabSelected(val tab: TripsTab) : TripsUiAction
    data object Retry : TripsUiAction
}
