package com.localbuzz.app.feature.trips.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.itinerary.ConflictDetector
import com.localbuzz.app.core.itinerary.DayGrouper
import com.localbuzz.app.core.itinerary.ItineraryDistanceCalculator
import com.localbuzz.app.core.itinerary.TripConflictSeverity
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.ReorderTripItemsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
    private val reorderTripItemsUseCase: ReorderTripItemsUseCase,
) : ViewModel() {

    val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }

    private val _uiState = MutableStateFlow(TripDetailUiState())
    val uiState: StateFlow<TripDetailUiState> = _uiState.asStateFlow()

    private var latestTrip: Trip? = null
    private var latestItems: List<TripItem> = emptyList()

    init {
        observe()
    }

    fun onAction(action: TripDetailUiAction) {
        when (action) {
            TripDetailUiAction.Retry -> observe()
            TripDetailUiAction.Share -> Unit // side effect (Sharesheet) is launched by the Composable, which owns a Context
            is TripDetailUiAction.MoveItemUp -> move(action.itemId, -1)
            is TripDetailUiAction.MoveItemDown -> move(action.itemId, 1)
            is TripDetailUiAction.RequestDeleteItem -> _uiState.update { it.copy(pendingDeleteItemId = action.itemId) }
            TripDetailUiAction.DismissDeleteItem -> _uiState.update { it.copy(pendingDeleteItemId = null) }
            TripDetailUiAction.ConfirmDeleteItem -> deletePendingItem()
            is TripDetailUiAction.AddToCalendar -> Unit // side effect launched by the Composable
            TripDetailUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun observe() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            combine(tripRepository.observeTrip(tripId), tripRepository.observeTripItems(tripId)) { tripResult, itemsResult ->
                tripResult to itemsResult
            }.collect { (tripResult, itemsResult) ->
                val tripSuccess = tripResult as? DomainResult.Success
                val itemsSuccess = itemsResult as? DomainResult.Success
                val trip = tripSuccess?.value?.value
                if (trip == null) {
                    val error = (tripResult as? DomainResult.Failure)?.error
                    _uiState.update { current -> if (current.trip != null) current else current.copy(isLoading = false, error = error) }
                    return@collect
                }
                latestTrip = trip
                latestItems = itemsSuccess?.value?.value.orEmpty()
                val isOffline = tripSuccess.value.isFromCache || itemsSuccess?.value?.isFromCache == true

                val conflicts = ConflictDetector.detectConflicts(trip, latestItems)
                val days = DayGrouper.groupByDay(trip, latestItems).map { day ->
                    val distances = ItineraryDistanceCalculator.computeDaySegments(day.items)
                    DayUiModel(
                        date = day.date,
                        items = day.items.mapIndexed { index, item ->
                            ItineraryItemUiModel(
                                item = item,
                                conflicts = conflicts.filter { item.id in it.itemIds },
                                distanceFromPreviousMiles = if (index == 0) null else distances.getOrNull(index - 1)?.distanceMiles,
                            )
                        },
                    )
                }
                val unscheduled = DayGrouper.unscheduledItems(latestItems).map { item ->
                    ItineraryItemUiModel(item = item, conflicts = conflicts.filter { item.id in it.itemIds }, distanceFromPreviousMiles = null)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        trip = trip,
                        days = days,
                        unscheduledItems = unscheduled,
                        hasBlockingConflicts = conflicts.any { c -> c.severity == TripConflictSeverity.BLOCKING },
                        isOffline = isOffline,
                        error = null,
                    )
                }
            }
        }
    }

    private fun move(itemId: String, delta: Int) {
        val trip = latestTrip ?: return
        val item = latestItems.firstOrNull { it.id == itemId } ?: return
        val dayItems = if (item.date != null) {
            DayGrouper.groupByDay(trip, latestItems).firstOrNull { it.date == item.date }?.items
        } else {
            DayGrouper.unscheduledItems(latestItems)
        } ?: return
        val currentIndex = dayItems.indexOfFirst { it.id == itemId }
        val targetIndex = currentIndex + delta
        if (currentIndex < 0 || targetIndex !in dayItems.indices) return
        val reordered = dayItems.toMutableList().apply {
            val moved = removeAt(currentIndex)
            add(targetIndex, moved)
        }
        viewModelScope.launch {
            val result = reorderTripItemsUseCase(tripId, reordered.map { it.id })
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(transientMessage = "Couldn't reorder — try again.") }
            }
        }
    }

    private fun deletePendingItem() {
        val itemId = uiState.value.pendingDeleteItemId ?: return
        _uiState.update { it.copy(pendingDeleteItemId = null) }
        viewModelScope.launch {
            val result = tripRepository.deleteTripItem(tripId, itemId)
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(transientMessage = "Couldn't remove that item — try again.") }
            }
        }
    }
}
