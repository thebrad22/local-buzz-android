package com.localbuzz.app.feature.trips.itemeditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.TripItemValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Backs both `trips/{tripId}/item/create` and `trips/{tripId}/item/{itemId}/edit` — [itemId] is null in create mode. Navigation Compose stores typed-route args in [SavedStateHandle] under their field names, so reading them directly here works for either route without needing two near-identical ViewModels. */
@HiltViewModel
class ItemEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
) : ViewModel() {

    private val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }
    private val itemId: String? = savedStateHandle.get<String>("itemId")

    private val _uiState = MutableStateFlow(ItemEditorUiState(isEditMode = itemId != null))
    val uiState: StateFlow<ItemEditorUiState> = _uiState.asStateFlow()

    private var nextSortOrder: Int = 0
    private var loadedItem: TripItem? = null

    init {
        load()
    }

    fun onAction(action: ItemEditorUiAction) {
        when (action) {
            is ItemEditorUiAction.TypeChanged -> _uiState.update { it.copy(itemType = action.value) }
            is ItemEditorUiAction.TitleChanged -> _uiState.update { it.copy(title = action.value, fieldErrors = emptyMap()) }
            is ItemEditorUiAction.DateChanged -> _uiState.update { it.copy(date = action.value, fieldErrors = emptyMap()) }
            ItemEditorUiAction.DateCleared -> _uiState.update { it.copy(date = null) }
            is ItemEditorUiAction.StartTimeChanged -> _uiState.update { it.copy(startTime = action.value.ifBlank { null }, fieldErrors = emptyMap()) }
            is ItemEditorUiAction.EndTimeChanged -> _uiState.update { it.copy(endTime = action.value.ifBlank { null }, fieldErrors = emptyMap()) }
            is ItemEditorUiAction.VenueChanged -> _uiState.update { it.copy(venueName = action.value) }
            is ItemEditorUiAction.AddressLine1Changed -> _uiState.update { it.copy(addressLine1 = action.value) }
            is ItemEditorUiAction.CityChanged -> _uiState.update { it.copy(city = action.value) }
            is ItemEditorUiAction.StateChanged -> _uiState.update { it.copy(state = action.value) }
            is ItemEditorUiAction.PostalCodeChanged -> _uiState.update { it.copy(postalCode = action.value) }
            is ItemEditorUiAction.CountryChanged -> _uiState.update { it.copy(country = action.value) }
            is ItemEditorUiAction.LatitudeChanged -> _uiState.update { it.copy(latitude = action.value, fieldErrors = emptyMap()) }
            is ItemEditorUiAction.LongitudeChanged -> _uiState.update { it.copy(longitude = action.value, fieldErrors = emptyMap()) }
            is ItemEditorUiAction.CostLabelChanged -> _uiState.update { it.copy(costLabel = action.value) }
            is ItemEditorUiAction.NotesChanged -> _uiState.update { it.copy(notes = action.value, fieldErrors = emptyMap()) }
            is ItemEditorUiAction.IsFixedChanged -> _uiState.update { it.copy(isFixed = action.value) }
            ItemEditorUiAction.Save -> save()
            ItemEditorUiAction.SaveErrorShown -> _uiState.update { it.copy(saveError = null) }
            ItemEditorUiAction.RequestDelete -> _uiState.update { it.copy(pendingDelete = true) }
            ItemEditorUiAction.DismissDelete -> _uiState.update { it.copy(pendingDelete = false) }
            ItemEditorUiAction.ConfirmDelete -> delete()
        }
    }

    private fun load() {
        viewModelScope.launch {
            val tripResult = tripRepository.getTrip(tripId)
            val trip = (tripResult as? DomainResult.Success)?.value
            if (trip == null) {
                _uiState.update { it.copy(isLoading = false, loadError = true) }
                return@launch
            }
            val currentItemId = itemId
            if (currentItemId == null) {
                val items = (tripRepository.getTripItems(tripId) as? DomainResult.Success)?.value.orEmpty()
                nextSortOrder = items.size
                _uiState.update {
                    it.copy(isLoading = false, tripStartDate = trip.startDate, tripEndDate = trip.endDate, date = trip.startDate)
                }
            } else {
                when (val itemResult = tripRepository.getTripItem(tripId, currentItemId)) {
                    is DomainResult.Success -> {
                        val item = itemResult.value
                        loadedItem = item
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                tripStartDate = trip.startDate,
                                tripEndDate = trip.endDate,
                                isFactLocked = item.type == TripItemType.LOCAL_EVENT || item.type == TripItemType.EXTERNAL_EVENT,
                                itemType = item.type,
                                title = item.title,
                                date = item.date,
                                startTime = item.startTime,
                                endTime = item.endTime,
                                venueName = item.venueName.orEmpty(),
                                addressLine1 = item.address?.line1.orEmpty(),
                                city = item.address?.city.orEmpty(),
                                state = item.address?.state.orEmpty(),
                                postalCode = item.address?.postalCode.orEmpty(),
                                country = item.address?.country.orEmpty(),
                                latitude = item.geo?.latitude?.toString().orEmpty(),
                                longitude = item.geo?.longitude?.toString().orEmpty(),
                                costLabel = item.costLabel.orEmpty(),
                                notes = item.notes.orEmpty(),
                                isFixed = item.isFixed,
                            )
                        }
                    }
                    is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = true) }
                }
            }
        }
    }

    private fun buildAddress(state: ItemEditorUiState): Address? =
        if (state.addressLine1.isBlank() && state.city.isBlank()) {
            null
        } else {
            Address(
                line1 = state.addressLine1.trim(),
                line2 = null,
                city = state.city.trim(),
                state = state.state.trim(),
                postalCode = state.postalCode.trim(),
                country = state.country.trim().ifBlank { "US" },
            )
        }

    private fun buildGeo(state: ItemEditorUiState): GeoLocation? {
        val lat = state.latitude.toDoubleOrNull()
        val lng = state.longitude.toDoubleOrNull()
        if (lat == null || lng == null) return null
        return runCatching { GeoLocation(lat, lng) }.getOrNull()
    }

    private fun save() {
        val state = uiState.value
        val geo = buildGeo(state)
        val validation = TripItemValidation.validate(
            title = state.title, date = state.date, startTime = state.startTime, endTime = state.endTime,
            tripStartDate = state.tripStartDate, tripEndDate = state.tripEndDate, notes = state.notes, geo = geo, sourceUrl = null,
        )
        if (!validation.isValid) {
            _uiState.update { it.copy(fieldErrors = validation.errors) }
            return
        }
        if ((state.latitude.isNotBlank() || state.longitude.isNotBlank()) && geo == null) {
            _uiState.update { it.copy(fieldErrors = mapOf("coordinates" to "Enter a valid latitude and longitude, or leave both blank.")) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            val address = buildAddress(state)
            val result = if (state.isEditMode && itemId != null) {
                tripRepository.updateTripItem(
                    tripId = tripId, itemId = itemId, title = state.title.trim(), date = state.date,
                    startTime = state.startTime, endTime = state.endTime, timezone = loadedItem?.timezone,
                    venueName = state.venueName.trim().ifBlank { null }, address = address, geo = geo,
                    costLabel = state.costLabel.trim().ifBlank { null }, notes = state.notes.trim().ifBlank { null },
                    isFixed = state.isFixed,
                )
            } else {
                tripRepository.createTripItem(
                    tripId = tripId, type = state.itemType, eventId = null, externalEventSnapshot = null,
                    title = state.title.trim(), date = state.date, startTime = state.startTime, endTime = state.endTime,
                    timezone = null, venueName = state.venueName.trim().ifBlank { null }, address = address, geo = geo,
                    costLabel = state.costLabel.trim().ifBlank { null }, sourceType = SourceType.USER_SUBMITTED,
                    sourceUrl = null, sourceName = null, notes = state.notes.trim().ifBlank { null },
                    sortOrder = nextSortOrder, isFixed = state.isFixed,
                )
            }
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSaving = false, didSave = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, saveError = "Couldn't save this item — try again.") }
            }
        }
    }

    private fun delete() {
        val currentItemId = itemId ?: return
        _uiState.update { it.copy(pendingDelete = false, isSaving = true) }
        viewModelScope.launch {
            when (tripRepository.deleteTripItem(tripId, currentItemId)) {
                is DomainResult.Success -> _uiState.update { it.copy(isSaving = false, didDelete = true) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, saveError = "Couldn't remove this item — try again.") }
            }
        }
    }
}
