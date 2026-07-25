package com.localbuzz.app.feature.trips.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.location.TimezoneResolver
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.TripValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The 7-step create-trip stepper (`APP_SPEC.md` §4.4: Destination → Dates →
 * Interests → Budget → Pace → Transportation → Review). Timezone resolution
 * happens best-effort at destination selection via the same
 * [TimezoneResolver] onboarding's Location step uses ("when possible" —
 * this chunk's [com.localbuzz.app.core.location.DefaultTimezoneResolver]
 * falls back to the device zone, a tracked limitation, not a new one this
 * chunk introduces).
 */
@HiltViewModel
class CreateTripViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val geocodingRepository: GeocodingRepository,
    private val timezoneResolver: TimezoneResolver,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateTripUiState())
    val uiState: StateFlow<CreateTripUiState> = _uiState.asStateFlow()

    fun onAction(action: CreateTripUiAction) {
        when (action) {
            CreateTripUiAction.NextStep -> advance()
            CreateTripUiAction.PreviousStep -> retreat()
            is CreateTripUiAction.NameChanged -> _uiState.update { it.copy(name = action.value, fieldErrors = emptyMap()) }
            is CreateTripUiAction.DestinationQueryChanged -> _uiState.update { it.copy(destinationQuery = action.value) }
            CreateTripUiAction.SearchDestination -> searchDestination()
            is CreateTripUiAction.DestinationSelected -> selectDestination(action.selection)
            is CreateTripUiAction.StartDateChanged -> _uiState.update { it.copy(startDate = action.value, fieldErrors = emptyMap()) }
            is CreateTripUiAction.EndDateChanged -> _uiState.update { it.copy(endDate = action.value, fieldErrors = emptyMap()) }
            is CreateTripUiAction.InterestToggled -> toggleInterest(action.id)
            is CreateTripUiAction.TravelerTypeChanged -> _uiState.update { it.copy(travelerType = action.value) }
            is CreateTripUiAction.BudgetChanged -> _uiState.update { it.copy(budget = action.value) }
            is CreateTripUiAction.PaceChanged -> _uiState.update { it.copy(pace = action.value) }
            is CreateTripUiAction.TransportModeChanged -> _uiState.update { it.copy(transportMode = action.value) }
            CreateTripUiAction.Submit -> submit()
            CreateTripUiAction.SubmitErrorShown -> _uiState.update { it.copy(submitError = null) }
        }
    }

    private fun advance() {
        val current = uiState.value
        val validationErrors = validateStep(current)
        if (validationErrors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = validationErrors) }
            return
        }
        if (current.step.index >= CreateTripStep.entries.lastIndex) return
        _uiState.update { it.copy(step = CreateTripStep.entries[it.step.index + 1], fieldErrors = emptyMap()) }
    }

    private fun retreat() {
        val current = uiState.value
        if (current.step.index == 0) return
        _uiState.update { it.copy(step = CreateTripStep.entries[it.step.index - 1], fieldErrors = emptyMap()) }
    }

    private fun validateStep(state: CreateTripUiState): Map<String, String> {
        val fullValidation = TripValidation.validate(
            name = state.name,
            destinationLabel = state.selectedDestination?.label ?: state.destinationQuery.ifBlank { null },
            startDate = state.startDate,
            endDate = state.endDate,
            interests = state.selectedInterests.toList(),
        ).errors
        return when (state.step) {
            CreateTripStep.BASICS -> fullValidation.filterKeys { it == "name" || it == "destination" }
            CreateTripStep.DATES -> fullValidation.filterKeys { it == "startDate" || it == "endDate" }
            CreateTripStep.INTERESTS -> fullValidation.filterKeys { it == "interests" }
            else -> emptyMap()
        }
    }

    private fun searchDestination() {
        val query = uiState.value.destinationQuery
        if (query.isBlank()) return
        _uiState.update { it.copy(isSearchingDestination = true) }
        viewModelScope.launch {
            val result = geocodingRepository.search(query)
            _uiState.update {
                it.copy(
                    isSearchingDestination = false,
                    destinationResults = (result as? DomainResult.Success)?.value.orEmpty(),
                )
            }
        }
    }

    private fun selectDestination(selection: com.localbuzz.app.domain.model.LocationSelection) {
        _uiState.update {
            it.copy(selectedDestination = selection, destinationQuery = selection.label, destinationResults = emptyList(), fieldErrors = emptyMap())
        }
        val geo = selection.geo ?: return
        if (!selection.timezone.isNullOrBlank()) return
        viewModelScope.launch {
            val zone = timezoneResolver.resolve(geo)
            _uiState.update { current ->
                if (current.selectedDestination == selection) current.copy(selectedDestination = selection.copy(timezone = zone)) else current
            }
        }
    }

    private fun toggleInterest(id: String) {
        _uiState.update {
            val next = if (id in it.selectedInterests) it.selectedInterests - id else it.selectedInterests + id
            it.copy(selectedInterests = next, fieldErrors = emptyMap())
        }
    }

    private fun submit() {
        val state = uiState.value
        val startDate = state.startDate
        val endDate = state.endDate
        val uid = authRepository.currentUser()?.uid
        if (uid == null) {
            _uiState.update { it.copy(submitError = "Sign in to create a trip.") }
            return
        }
        val validation = TripValidation.validate(state.name, state.selectedDestination?.label ?: state.destinationQuery, startDate, endDate, state.selectedInterests.toList())
        if (!validation.isValid || startDate == null || endDate == null) {
            _uiState.update { it.copy(fieldErrors = validation.errors, step = CreateTripStep.BASICS) }
            return
        }
        _uiState.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            val destination = state.selectedDestination
            val result = tripRepository.createTrip(
                ownerUid = uid,
                name = state.name.trim(),
                destinationLabel = destination?.label ?: state.destinationQuery.trim().ifBlank { null },
                destinationGeo = destination?.geo,
                destinationGeohash = destination?.geohash,
                destinationCity = destination?.city,
                destinationState = destination?.state,
                destinationCountry = destination?.country,
                timezone = destination?.timezone,
                startDate = startDate,
                endDate = endDate,
                interests = state.selectedInterests.toList(),
                travelerType = state.travelerType?.id,
                budget = state.budget?.id,
                pace = state.pace,
                transportMode = state.transportMode,
            )
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(isSubmitting = false, createdTripId = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(isSubmitting = false, submitError = "Couldn't create your trip — try again.") }
            }
        }
    }
}
