package com.localbuzz.app.feature.trips.map

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import java.time.LocalDate

data class TripMapUiState(
    val isLoading: Boolean = true,
    val trip: Trip? = null,
    val availableDays: List<LocalDate> = emptyList(),
    /** `null` means "all days". */
    val selectedDay: LocalDate? = null,
    val itemsForSelectedScope: List<TripItem> = emptyList(),
    val selectedItemId: String? = null,
    val showList: Boolean = false,
    val error: DomainError? = null,
) {
    val markers: List<TripItem> get() = itemsForSelectedScope.filter { it.geo != null }
    val selectedItem: TripItem? get() = itemsForSelectedScope.firstOrNull { it.id == selectedItemId }
}

sealed interface TripMapUiAction {
    data class DaySelected(val day: LocalDate?) : TripMapUiAction
    data class ItemSelected(val itemId: String?) : TripMapUiAction
    data object ToggleListView : TripMapUiAction
    data object Retry : TripMapUiAction
}
