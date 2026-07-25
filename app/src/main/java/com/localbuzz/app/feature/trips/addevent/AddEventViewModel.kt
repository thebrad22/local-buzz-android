package com.localbuzz.app.feature.trips.addevent

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryRequest
import com.localbuzz.app.domain.usecase.trips.NotConfiguredExternalEventDiscoveryService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Lists saved events plus events published near the trip's destination, and
 * adds a chosen one as a [TripItemType.LOCAL_EVENT] itinerary item. Timezone
 * conversion (`Event.startAt`, an `Instant`) to the [TripItem]'s date-only
 * `LocalDate` + `HH:mm` fields happens here, in the event's own timezone if
 * known — the concrete instance of "timezone-aware" scheduling this chunk's
 * brief calls for. See `TRIPS.md`.
 */
@HiltViewModel
class AddEventViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
    private val eventRepository: EventRepository,
    private val savedItemRepository: SavedItemRepository,
    private val authRepository: AuthRepository,
    private val discoveryService: NotConfiguredExternalEventDiscoveryService,
) : ViewModel() {

    private val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }
    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(AddEventUiState())
    val uiState: StateFlow<AddEventUiState> = _uiState.asStateFlow()

    private var trip: Trip? = null
    private var nextSortOrder = 0

    init {
        load()
    }

    fun onAction(action: AddEventUiAction) {
        when (action) {
            is AddEventUiAction.AddEvent -> addEvent(action.event)
            AddEventUiAction.Retry -> load()
            AddEventUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val tripResult = tripRepository.getTrip(tripId)
            val loadedTrip = (tripResult as? DomainResult.Success)?.value
            if (loadedTrip == null) {
                _uiState.update { it.copy(isLoading = false, error = (tripResult as? DomainResult.Failure)?.error) }
                return@launch
            }
            trip = loadedTrip
            val items = (tripRepository.getTripItems(tripId) as? DomainResult.Success)?.value.orEmpty()
            nextSortOrder = items.size
            val addedIds = items.mapNotNull { it.eventId }.toSet()

            val nearby = loadedTrip.destinationGeo?.let { geo ->
                (eventRepository.queryPublishedEventsNear(geo.latitude, geo.longitude, NEARBY_RADIUS_MILES, limit = NEARBY_LIMIT) as? DomainResult.Success)
                    ?.value?.matches?.map { it.item }
                    .orEmpty()
            }.orEmpty()

            val saved = loadSavedEvents()
            val discovery = discoveryService.discover(
                ExternalEventDiscoveryRequest(
                    tripId = tripId,
                    destinationLabel = loadedTrip.destinationLabel,
                    destinationGeo = loadedTrip.destinationGeo,
                    startDate = loadedTrip.startDate,
                    endDate = loadedTrip.endDate,
                    interests = loadedTrip.interests,
                ),
            )

            _uiState.update {
                it.copy(
                    isLoading = false,
                    destinationLabel = loadedTrip.destinationLabel,
                    destinationConfigured = loadedTrip.destinationGeo != null,
                    tripStartDate = loadedTrip.startDate,
                    tripEndDate = loadedTrip.endDate,
                    tripInterests = loadedTrip.interests,
                    discoveryResult = discovery,
                    savedEvents = saved,
                    nearbyEvents = nearby,
                    addedEventIds = addedIds,
                )
            }
        }
    }

    private suspend fun loadSavedEvents(): List<Event> {
        val currentUid = uid ?: return emptyList()
        val savedResult = savedItemRepository.observeSavedItems(currentUid).firstOrNull()
        val savedItems = (savedResult as? DomainResult.Success)?.value.orEmpty()
        val eventIds = savedItems.filter { it.entityType == SavedItemEntityType.EVENT }.map { it.entityId }
        return coroutineScope {
            eventIds.map { id -> async { (eventRepository.getEvent(id) as? DomainResult.Success)?.value } }.awaitAll().filterNotNull()
        }
    }

    private fun addEvent(event: Event) {
        val currentTrip = trip ?: return
        if (event.id in uiState.value.addedEventIds) return
        _uiState.update { it.copy(addingEventId = event.id) }
        viewModelScope.launch {
            val zone = runCatching { ZoneId.of(event.timezone ?: currentTrip.timezone ?: ZoneId.systemDefault().id) }
                .getOrDefault(ZoneId.systemDefault())
            val startLocal = LocalDateTime.ofInstant(event.startAt, zone)
            val endLocal = event.endAt?.let { LocalDateTime.ofInstant(it, zone) }
            val result = tripRepository.createTripItem(
                tripId = tripId,
                type = TripItemType.LOCAL_EVENT,
                eventId = event.id,
                externalEventSnapshot = null,
                title = event.title,
                date = startLocal.toLocalDate(),
                startTime = startLocal.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                endTime = endLocal?.toLocalTime()?.format(DateTimeFormatter.ofPattern("HH:mm")),
                timezone = zone.id,
                venueName = event.venueName,
                address = event.address,
                geo = event.geo,
                costLabel = event.cost.toLabel(),
                sourceType = event.sourceType.takeIf { it != SourceType.UNKNOWN } ?: SourceType.BUSINESS,
                sourceUrl = null,
                sourceName = null,
                notes = null,
                sortOrder = nextSortOrder,
                isFixed = false,
            )
            when (result) {
                is DomainResult.Success -> {
                    nextSortOrder++
                    _uiState.update { it.copy(addingEventId = null, addedEventIds = it.addedEventIds + event.id, transientMessage = "Added to your trip.") }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(addingEventId = null, transientMessage = "Couldn't add that event — try again.") }
            }
        }
    }

    private companion object {
        const val NEARBY_RADIUS_MILES = 25.0
        const val NEARBY_LIMIT = 30
    }
}

private fun Cost?.toLabel(): String? = when (this?.type) {
    null -> null
    CostType.FREE -> "Free"
    CostType.FIXED -> minAmount?.let { formatAmount(it, currency) }
    CostType.RANGE -> if (minAmount != null && maxAmount != null) {
        "${formatAmount(minAmount, currency)}–${formatAmount(maxAmount, currency)}"
    } else {
        displayLabel
    }
    CostType.UNKNOWN -> displayLabel
}

private fun formatAmount(amount: Double, currency: String?): String {
    val symbol = if (currency.isNullOrBlank() || currency == "USD") "$" else "$currency "
    return if (amount == amount.toLong().toDouble()) "$symbol${amount.toLong()}" else "$symbol$amount"
}
