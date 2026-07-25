package com.localbuzz.app.feature.trips.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.TripValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EditTripViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
) : ViewModel() {

    private val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }
    private var loaded: Trip? = null

    private val _uiState = MutableStateFlow(EditTripUiState())
    val uiState: StateFlow<EditTripUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: EditTripUiAction) {
        when (action) {
            is EditTripUiAction.NameChanged -> _uiState.update { it.copy(name = action.value, fieldErrors = emptyMap()) }
            is EditTripUiAction.StartDateChanged -> _uiState.update { it.copy(startDate = action.value, fieldErrors = emptyMap()) }
            is EditTripUiAction.EndDateChanged -> _uiState.update { it.copy(endDate = action.value, fieldErrors = emptyMap()) }
            is EditTripUiAction.InterestToggled -> _uiState.update {
                val next = if (action.id in it.interests) it.interests - action.id else it.interests + action.id
                it.copy(interests = next)
            }
            is EditTripUiAction.PaceChanged -> _uiState.update { it.copy(pace = action.value) }
            is EditTripUiAction.TransportModeChanged -> _uiState.update { it.copy(transportMode = action.value) }
            EditTripUiAction.ArchiveToggled -> _uiState.update {
                it.copy(status = if (it.status == TripStatus.ARCHIVED) TripStatus.ACTIVE else TripStatus.ARCHIVED)
            }
            EditTripUiAction.Save -> save()
            EditTripUiAction.SaveErrorShown -> _uiState.update { it.copy(saveError = null) }
            EditTripUiAction.RequestDelete -> _uiState.update { it.copy(pendingDelete = true) }
            EditTripUiAction.DismissDelete -> _uiState.update { it.copy(pendingDelete = false) }
            EditTripUiAction.ConfirmDelete -> delete()
        }
    }

    private fun load() {
        viewModelScope.launch {
            when (val result = tripRepository.getTrip(tripId)) {
                is DomainResult.Success -> {
                    loaded = result.value
                    val trip = result.value
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            name = trip.name,
                            destinationLabel = trip.destinationLabel.orEmpty(),
                            startDate = trip.startDate,
                            endDate = trip.endDate,
                            interests = trip.interests.toSet(),
                            travelerType = trip.travelerType,
                            budget = trip.budget,
                            pace = trip.pace,
                            transportMode = trip.transportMode,
                            status = trip.status,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = true) }
            }
        }
    }

    private fun save() {
        val state = uiState.value
        val startDate = state.startDate
        val endDate = state.endDate
        val original = loaded
        if (original == null || startDate == null || endDate == null) return
        val validation = TripValidation.validate(state.name, state.destinationLabel, startDate, endDate, state.interests.toList())
        if (!validation.isValid) {
            _uiState.update { it.copy(fieldErrors = validation.errors) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            val result = tripRepository.updateTrip(
                tripId = tripId,
                name = state.name.trim(),
                destinationLabel = original.destinationLabel,
                destinationGeo = original.destinationGeo,
                destinationGeohash = original.destinationGeohash,
                destinationCity = original.destinationCity,
                destinationState = original.destinationState,
                destinationCountry = original.destinationCountry,
                timezone = original.timezone,
                startDate = startDate,
                endDate = endDate,
                interests = state.interests.toList(),
                travelerType = state.travelerType,
                budget = state.budget,
                pace = state.pace,
                transportMode = state.transportMode,
                status = state.status,
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSaving = false, didSave = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, saveError = "Couldn't save your changes — try again.") }
            }
        }
    }

    private fun delete() {
        _uiState.update { it.copy(pendingDelete = false, isSaving = true) }
        viewModelScope.launch {
            when (tripRepository.deleteTrip(tripId)) {
                is DomainResult.Success -> _uiState.update { it.copy(isSaving = false, didDelete = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, saveError = "Couldn't delete this trip — try again.") }
            }
        }
    }
}
