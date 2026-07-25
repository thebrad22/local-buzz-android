package com.localbuzz.app.feature.trips.map

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.itinerary.DayGrouper
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TripMapViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
) : ViewModel() {

    private val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }

    private val _uiState = MutableStateFlow(TripMapUiState())
    val uiState: StateFlow<TripMapUiState> = _uiState.asStateFlow()

    private var latestItems: List<com.localbuzz.app.domain.model.TripItem> = emptyList()

    init {
        observe()
    }

    fun onAction(action: TripMapUiAction) {
        when (action) {
            is TripMapUiAction.DaySelected -> _uiState.update { it.copy(selectedDay = action.day, selectedItemId = null, itemsForSelectedScope = scoped(action.day)) }
            is TripMapUiAction.ItemSelected -> _uiState.update { it.copy(selectedItemId = action.itemId) }
            TripMapUiAction.ToggleListView -> _uiState.update { it.copy(showList = !it.showList) }
            TripMapUiAction.Retry -> observe()
        }
    }

    private fun scoped(day: java.time.LocalDate?): List<com.localbuzz.app.domain.model.TripItem> =
        if (day == null) latestItems else latestItems.filter { it.date == day }

    private fun observe() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            combine(tripRepository.observeTrip(tripId), tripRepository.observeTripItems(tripId)) { t, i -> t to i }
                .collect { (tripResult, itemsResult) ->
                    val trip = (tripResult as? DomainResult.Success)?.value?.value
                    if (trip == null) {
                        _uiState.update { current -> if (current.trip != null) current else current.copy(isLoading = false, error = (tripResult as? DomainResult.Failure)?.error) }
                        return@collect
                    }
                    latestItems = (itemsResult as? DomainResult.Success)?.value?.value.orEmpty()
                    val days = DayGrouper.groupByDay(trip, latestItems).filter { it.items.isNotEmpty() }.map { it.date }
                    _uiState.update { current ->
                        current.copy(isLoading = false, trip = trip, availableDays = days, itemsForSelectedScope = scoped(current.selectedDay), error = null)
                    }
                }
        }
    }
}
