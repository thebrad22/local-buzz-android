package com.localbuzz.app.feature.trips

enum class TripsTab(val label: String) {
    UPCOMING("Upcoming"),
    PAST("Past"),
}

data class TripsUiState(
    val selectedTab: TripsTab = TripsTab.UPCOMING,
)

sealed interface TripsUiAction {
    data class TabSelected(val tab: TripsTab) : TripsUiAction
}
