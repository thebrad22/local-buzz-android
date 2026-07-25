package com.localbuzz.app.feature.trips.detail

import com.localbuzz.app.core.itinerary.ItinerarySegment
import com.localbuzz.app.core.itinerary.TripConflict
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import java.time.LocalDate

data class ItineraryItemUiModel(
    val item: TripItem,
    val conflicts: List<TripConflict>,
    val distanceFromPreviousMiles: Double?,
)

data class DayUiModel(
    val date: LocalDate,
    val items: List<ItineraryItemUiModel>,
)

data class TripDetailUiState(
    val isLoading: Boolean = true,
    val trip: Trip? = null,
    val days: List<DayUiModel> = emptyList(),
    val unscheduledItems: List<ItineraryItemUiModel> = emptyList(),
    val hasBlockingConflicts: Boolean = false,
    val isOffline: Boolean = false,
    val error: DomainError? = null,
    val pendingDeleteItemId: String? = null,
    val transientMessage: String? = null,
) {
    val hasAnyItems: Boolean get() = days.any { it.items.isNotEmpty() } || unscheduledItems.isNotEmpty()
}

sealed interface TripDetailUiAction {
    data object Retry : TripDetailUiAction
    data object Share : TripDetailUiAction
    data class MoveItemUp(val itemId: String) : TripDetailUiAction
    data class MoveItemDown(val itemId: String) : TripDetailUiAction
    data class RequestDeleteItem(val itemId: String) : TripDetailUiAction
    data object ConfirmDeleteItem : TripDetailUiAction
    data object DismissDeleteItem : TripDetailUiAction
    data class AddToCalendar(val itemId: String) : TripDetailUiAction
    data object TransientMessageShown : TripDetailUiAction
}
