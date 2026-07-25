package com.localbuzz.app.feature.business.events

import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.usecase.business.EventFormValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class EventEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val eventRepository: EventRepository,
    private val geocodingRepository: GeocodingRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val businessId: String = requireNotNull(savedStateHandle.get<String>("businessId"))
    private val routeEventId: String? = savedStateHandle.get<String>("eventId")

    /** For a new event this is a client-generated ID, reused on every retry — the idempotency mechanism (see `BUSINESS_MANAGEMENT.md`). */
    private val workingEventId: String = routeEventId ?: UUID.randomUUID().toString()
    private var hasCreatedDocument = routeEventId != null

    private val _uiState = MutableStateFlow(EventEditorUiState(isEditMode = routeEventId != null, eventId = workingEventId))
    val uiState: StateFlow<EventEditorUiState> = _uiState.asStateFlow()

    init {
        if (routeEventId != null) load(routeEventId) else _uiState.update { it.copy(isLoading = false) }
    }

    fun onAction(action: EventEditorAction) {
        when (action) {
            EventEditorAction.Retry -> routeEventId?.let { load(it) }
            is EventEditorAction.TitleChanged -> _uiState.update { it.copy(title = action.value) }
            is EventEditorAction.CategorySelected -> _uiState.update { it.copy(category = action.value) }
            is EventEditorAction.DescriptionChanged -> _uiState.update { it.copy(description = action.value) }
            is EventEditorAction.ImageSelected -> uploadImage(action.localUri)
            EventEditorAction.RemoveImage -> _uiState.update { it.copy(imageLocalUri = null, imageRemoteUrl = null) }
            is EventEditorAction.VenueChanged -> _uiState.update { it.copy(venueName = action.value) }
            is EventEditorAction.AddressLine1Changed -> _uiState.update { it.copy(addressLine1 = action.value) }
            is EventEditorAction.CityChanged -> _uiState.update { it.copy(city = action.value) }
            is EventEditorAction.StateChanged -> _uiState.update { it.copy(state = action.value) }
            is EventEditorAction.PostalCodeChanged -> _uiState.update { it.copy(postalCode = action.value) }
            is EventEditorAction.CountryChanged -> _uiState.update { it.copy(country = action.value) }
            is EventEditorAction.TimezoneChanged -> _uiState.update { it.copy(timezone = action.value) }
            is EventEditorAction.StartAtChanged -> _uiState.update { it.copy(startAtEpochSeconds = action.epochSeconds) }
            is EventEditorAction.EndAtChanged -> _uiState.update { it.copy(endAtEpochSeconds = action.epochSeconds) }
            is EventEditorAction.RecurrenceChanged -> _uiState.update { it.copy(recurrence = action.value) }
            is EventEditorAction.CostTypeSelected -> _uiState.update { it.copy(costType = action.value) }
            is EventEditorAction.MinPriceChanged -> _uiState.update { it.copy(minPrice = action.value) }
            is EventEditorAction.MaxPriceChanged -> _uiState.update { it.copy(maxPrice = action.value) }
            is EventEditorAction.CurrencyChanged -> _uiState.update { it.copy(currency = action.value) }
            is EventEditorAction.TicketUrlChanged -> _uiState.update { it.copy(ticketUrl = action.value) }
            is EventEditorAction.CapacityChanged -> _uiState.update { it.copy(capacity = action.value) }
            is EventEditorAction.AgeRestrictionChanged -> _uiState.update { it.copy(ageRestriction = action.value) }
            is EventEditorAction.FamilyFriendlyChanged -> _uiState.update { it.copy(familyFriendly = action.value) }
            EventEditorAction.TogglePreview -> _uiState.update { it.copy(showPreview = !it.showPreview) }
            EventEditorAction.SaveDraft -> save()
            EventEditorAction.Publish -> publish()
            EventEditorAction.Unpublish -> transition { businessManagementRepository.unpublishEvent(workingEventId) }
            EventEditorAction.Duplicate -> duplicate()
            EventEditorAction.SoftDelete -> transition(onSuccess = { _uiState.update { it.copy(didDelete = true) } }) {
                businessManagementRepository.softDeleteEvent(workingEventId)
            }
            EventEditorAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load(eventId: String) {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = eventRepository.getEvent(eventId)) {
                is DomainResult.Success -> hydrate(result.value)
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private fun hydrate(event: Event) {
        _uiState.update {
            it.copy(
                isLoading = false, status = event.status, title = event.title, category = event.category,
                description = event.description.orEmpty(), imageRemoteUrl = event.imageUrl, venueName = event.venueName.orEmpty(),
                addressLine1 = event.address?.line1.orEmpty(), city = event.city.orEmpty(), state = event.state.orEmpty(),
                postalCode = event.address?.postalCode.orEmpty(), country = event.country.orEmpty(), geo = event.geo,
                geohash = event.geohash, timezone = event.timezone.orEmpty(), startAtEpochSeconds = event.startAt.epochSecond,
                endAtEpochSeconds = event.endAt?.epochSecond, recurrence = event.recurrence.orEmpty(),
                costType = event.cost?.type ?: CostType.FREE, minPrice = event.cost?.minAmount?.toString().orEmpty(),
                maxPrice = event.cost?.maxAmount?.toString().orEmpty(), currency = event.cost?.currency.orEmpty(),
                ticketUrl = event.ticketUrl.orEmpty(), capacity = event.capacity?.toString().orEmpty(),
                ageRestriction = event.ageRestriction.orEmpty(), familyFriendly = event.familyFriendly ?: true,
            )
        }
    }

    private fun buildCost(state: EventEditorUiState): Cost? = when (state.costType) {
        CostType.FREE -> Cost(CostType.FREE)
        CostType.FIXED -> Cost(CostType.FIXED, minAmount = state.minPrice.toDoubleOrNull())
        CostType.RANGE -> Cost(CostType.RANGE, minAmount = state.minPrice.toDoubleOrNull(), maxAmount = state.maxPrice.toDoubleOrNull(), currency = state.currency.ifBlank { null })
        CostType.UNKNOWN -> null
    }

    private fun validationErrors(state: EventEditorUiState): List<String> {
        val startAt = state.startAtEpochSeconds?.let { Instant.ofEpochSecond(it) } ?: Instant.now()
        val endAt = state.endAtEpochSeconds?.let { Instant.ofEpochSecond(it) }
        return EventFormValidation.validate(state.title, state.description.ifBlank { null }, startAt, endAt, buildCost(state), state.ticketUrl.ifBlank { null }, state.capacity.toIntOrNull())
    }

    /** Creates (first call) or updates (every call after) the working event document — see [hasCreatedDocument]. */
    private suspend fun performSave(): DomainResult<Unit> {
        val state = _uiState.value
        val startAt = state.startAtEpochSeconds?.let { Instant.ofEpochSecond(it) } ?: Instant.now()
        val endAt = state.endAtEpochSeconds?.let { Instant.ofEpochSecond(it) }
        val cost = buildCost(state)
        val capacity = state.capacity.toIntOrNull()

        val address = if (state.addressLine1.isNotBlank()) Address(state.addressLine1, null, state.city, state.state, state.postalCode, state.country) else null
        val resolved = if (state.city.isNotBlank()) geocodingRepository.resolveManual(state.city, state.state, state.country, state.postalCode) else null
        val geo = resolved?.geo ?: state.geo
        val geohash = resolved?.geohash ?: state.geohash
        val timezone = state.timezone.ifBlank { resolved?.timezone }

        val result = if (!hasCreatedDocument) {
            businessManagementRepository.createEventDraft(
                eventId = workingEventId, ownerUid = authRepository.currentUser()?.uid.orEmpty(), businessId = businessId,
                organizerName = null, title = state.title.trim(), normalizedTitle = state.title.trim().lowercase(),
                description = state.description.trim().ifBlank { null }, category = state.category, imageUrl = state.imageRemoteUrl,
                venueName = state.venueName.trim().ifBlank { null }, address = address, geo = geo, geohash = geohash,
                city = state.city.trim().ifBlank { null }, state = state.state.trim().ifBlank { null }, country = state.country.trim().ifBlank { null },
                timezone = timezone, startAt = startAt, endAt = endAt, cost = cost, ticketUrl = state.ticketUrl.trim().ifBlank { null },
                familyFriendly = state.familyFriendly, ageRestriction = state.ageRestriction.trim().ifBlank { null }, capacity = capacity,
            )
        } else {
            businessManagementRepository.updateEvent(
                eventId = workingEventId, title = state.title.trim(), normalizedTitle = state.title.trim().lowercase(),
                description = state.description.trim().ifBlank { null }, category = state.category, imageUrl = state.imageRemoteUrl,
                venueName = state.venueName.trim().ifBlank { null }, address = address, geo = geo, geohash = geohash,
                city = state.city.trim().ifBlank { null }, state = state.state.trim().ifBlank { null }, country = state.country.trim().ifBlank { null },
                timezone = timezone, startAt = startAt, endAt = endAt, cost = cost, ticketUrl = state.ticketUrl.trim().ifBlank { null },
                familyFriendly = state.familyFriendly, ageRestriction = state.ageRestriction.trim().ifBlank { null }, capacity = capacity,
            )
        }
        if (result is DomainResult.Success) hasCreatedDocument = true
        return result
    }

    private fun save() {
        val errors = validationErrors(_uiState.value)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }
        _uiState.update { it.copy(isSaving = true, fieldErrors = emptyList()) }
        viewModelScope.launch {
            when (performSave()) {
                is DomainResult.Success -> _uiState.update { it.copy(isSaving = false, transientMessage = "Draft saved.") }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, transientMessage = "Couldn't save — try again.") }
            }
        }
    }

    private fun publish() {
        val errors = validationErrors(_uiState.value)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }
        _uiState.update { it.copy(isSaving = true, fieldErrors = emptyList()) }
        viewModelScope.launch {
            val saveResult = performSave()
            if (saveResult is DomainResult.Failure) {
                _uiState.update { it.copy(isSaving = false, transientMessage = "Couldn't save — try again.") }
                return@launch
            }
            when (businessManagementRepository.publishEvent(workingEventId)) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(isSaving = false, status = com.localbuzz.app.domain.model.EventStatus.PUBLISHED, transientMessage = "Published.") }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isSaving = false, transientMessage = "Couldn't publish — try again.") }
            }
        }
    }

    private fun duplicate() {
        viewModelScope.launch {
            when (val original = eventRepository.getEvent(workingEventId)) {
                is DomainResult.Success -> {
                    val newId = UUID.randomUUID().toString()
                    val currentUid = authRepository.currentUser()?.uid.orEmpty()
                    when (businessManagementRepository.duplicateEvent(newId, currentUid, original.value)) {
                        is DomainResult.Success -> _uiState.update { it.copy(duplicatedEventId = newId) }
                        is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't duplicate — try again.") }
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't duplicate — try again.") }
            }
        }
    }

    private fun transition(onSuccess: () -> Unit = {}, block: suspend () -> DomainResult<Unit>) {
        viewModelScope.launch {
            when (block()) {
                is DomainResult.Success -> {
                    onSuccess()
                    routeEventId?.let { load(it) }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(transientMessage = "Couldn't complete that action — try again.") }
            }
        }
    }

    private fun uploadImage(localUri: String) {
        _uiState.update { it.copy(imageLocalUri = localUri, imageUploadProgress = 0f) }
        viewModelScope.launch {
            val result = businessManagementRepository.uploadEventImage(businessId, workingEventId, localUri.toUri()) { progress ->
                _uiState.update { it.copy(imageUploadProgress = progress) }
            }
            when (result) {
                is DomainResult.Success -> _uiState.update { it.copy(imageRemoteUrl = result.value, imageUploadProgress = null) }
                is DomainResult.Failure -> _uiState.update { it.copy(imageUploadProgress = null, transientMessage = "Image upload failed.") }
            }
        }
    }
}
