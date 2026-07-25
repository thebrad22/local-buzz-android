package com.localbuzz.app.feature.trips.discovery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.ExternalEventDiscoveryRepositoryImpl
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.model.ExternalEventSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Backs every screen in this chunk's `find-events` flow (Setup/Filters/
 * Results/Detail) — scoped to [TripEventDiscoverySetupRoute]'s own
 * back-stack entry and shared across the other three routes the same way
 * `HomeSeeAllScreen` reuses `HomeViewModel` (`PROJECT_STATE.md` decision
 * #39), so navigating Setup -> Results -> Detail never re-queries.
 *
 * Constructor-injects the concrete [ExternalEventDiscoveryRepositoryImpl]
 * rather than the [com.localbuzz.app.data.repository.ExternalEventDiscoveryRepository]
 * interface — this chunk's file ownership doesn't include `di/`, so it
 * can't add a Hilt `@Binds` any more than Trips Core's `AddEventViewModel`
 * could (see that file's own doc comment for the identical precedent). See
 * `feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` for the one-line
 * `@Binds` addition a future integration pass should make.
 *
 * [EventDiscoverySearchPhase] progression is a client-side, elapsed-time
 * heuristic, not real backend progress — `discoverExternalEvents` is one
 * atomic callable, not a streaming API, so there is no real intermediate
 * signal to report. Advancing through named phases on a timer (cancelled
 * the instant a real response arrives) is honest about *what kind* of work
 * is happening without claiming a percentage it doesn't have (brief: "Do
 * not show fake progress percentages").
 */
@HiltViewModel
class TripEventDiscoveryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
    private val discoveryRepository: ExternalEventDiscoveryRepositoryImpl,
) : ViewModel() {

    private val tripId: String = requireNotNull(savedStateHandle.get<String>("tripId")) { "tripId is required" }

    private val _uiState = MutableStateFlow(TripEventDiscoveryUiState())
    val uiState: StateFlow<TripEventDiscoveryUiState> = _uiState.asStateFlow()

    private var trip: Trip? = null
    private var nextSortOrder = 0
    private var existingExternalSourceUrls: Set<String> = emptySet()

    init {
        loadTrip()
    }

    fun onAction(action: TripEventDiscoveryUiAction) {
        when (action) {
            TripEventDiscoveryUiAction.Search -> search()
            TripEventDiscoveryUiAction.RetryLoadTrip -> loadTrip()
            is TripEventDiscoveryUiAction.ToggleCategory -> _uiState.update {
                val current = it.selectedCategories
                it.copy(selectedCategories = if (action.category in current) current - action.category else current + action.category)
            }
            is TripEventDiscoveryUiAction.SetFreeOnly -> _uiState.update { it.copy(freeOnly = action.value) }
            is TripEventDiscoveryUiAction.SetFamilyFriendly -> _uiState.update { it.copy(familyFriendly = action.value) }
            is TripEventDiscoveryUiAction.SetRadiusMiles -> _uiState.update { it.copy(radiusMiles = action.value) }
            is TripEventDiscoveryUiAction.SaveCandidate -> saveCandidate(action.candidate)
            TripEventDiscoveryUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    /** True when [candidate] is already on this trip — either saved earlier this session, or found among the trip's existing items by source URL (a best-effort, persisted duplicate-save guard; external items have no stable `eventId` to key off of). */
    fun isAlreadySaved(candidate: DiscoveredEventCandidate): Boolean =
        candidate.candidateId in uiState.value.savedCandidateIds || candidate.sourceUrl in existingExternalSourceUrls

    private fun loadTrip() {
        _uiState.update { it.copy(isLoadingTrip = true, tripNotFound = false) }
        viewModelScope.launch {
            when (val result = tripRepository.getTrip(tripId)) {
                is DomainResult.Success -> {
                    val loadedTrip = result.value
                    trip = loadedTrip
                    val items = (tripRepository.getTripItems(tripId) as? DomainResult.Success)?.value.orEmpty()
                    nextSortOrder = items.size
                    existingExternalSourceUrls = items.mapNotNull { it.sourceUrl }.toSet()
                    _uiState.update {
                        it.copy(
                            isLoadingTrip = false,
                            destinationLabel = loadedTrip.destinationLabel ?: "",
                            destinationGeo = loadedTrip.destinationGeo,
                            destinationTimezone = loadedTrip.timezone,
                            startDate = loadedTrip.startDate,
                            endDate = loadedTrip.endDate,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoadingTrip = false, tripNotFound = true) }
            }
        }
    }

    private fun search() {
        val state = uiState.value
        val destGeo = state.destinationGeo ?: return
        val startDate = state.startDate ?: return
        val endDate = state.endDate ?: return
        if (!state.canSearch || state.isSearching) return

        _uiState.update { it.copy(searchPhase = EventDiscoverySearchPhase.CHECKING_CACHE, searchError = null) }
        viewModelScope.launch {
            val phaseJob = launch {
                delay(CACHE_PHASE_MS)
                advancePhase(EventDiscoverySearchPhase.SEARCHING_SOURCES)
                delay(SEARCH_PHASE_MS)
                advancePhase(EventDiscoverySearchPhase.STRUCTURING_DETAILS)
                delay(STRUCTURING_PHASE_MS)
                advancePhase(EventDiscoverySearchPhase.VALIDATING_RESULTS)
            }

            val request = EventDiscoverySearchRequest(
                tripId = tripId,
                destinationLabel = state.destinationLabel,
                destinationGeo = destGeo,
                destinationTimezone = state.destinationTimezone ?: ZoneId.systemDefault().id,
                startDate = startDate,
                endDate = endDate,
                categories = state.selectedCategories.toList(),
                freeOnly = state.freeOnly,
                familyFriendly = state.familyFriendly,
                radiusMiles = state.radiusMiles,
            )
            val result = discoveryRepository.searchEvents(request)
            phaseJob.cancel()

            when (result) {
                is DomainResult.Success -> {
                    val searchResult = result.value
                    _uiState.update {
                        it.copy(
                            searchPhase = null,
                            hasSearched = true,
                            resultStatus = searchResult.status,
                            resultMessage = searchResult.message,
                            candidates = searchResult.candidates,
                            quota = searchResult.quota,
                            backendAvailable = true,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(
                        searchPhase = null,
                        hasSearched = true,
                        searchError = result.error,
                        candidates = emptyList(),
                    )
                }
            }
        }
    }

    private fun advancePhase(phase: EventDiscoverySearchPhase) {
        _uiState.update { if (it.isSearching) it.copy(searchPhase = phase) else it }
    }

    private fun saveCandidate(candidate: DiscoveredEventCandidate) {
        if (isAlreadySaved(candidate) || uiState.value.savingCandidateId != null) return
        _uiState.update { it.copy(savingCandidateId = candidate.candidateId) }
        viewModelScope.launch {
            val currentTrip = trip
            val zone = candidate.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
                ?: currentTrip?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
                ?: ZoneId.systemDefault()
            val startLocal = LocalDateTime.ofInstant(candidate.startAt, zone)
            val endLocal = candidate.endAt?.let { LocalDateTime.ofInstant(it, zone) }
            val geo = if (candidate.latitude != null && candidate.longitude != null) {
                GeoLocation(candidate.latitude, candidate.longitude)
            } else {
                null
            }

            val result = tripRepository.createTripItem(
                tripId = tripId,
                type = TripItemType.EXTERNAL_EVENT,
                eventId = null,
                externalEventSnapshot = ExternalEventSnapshot(
                    title = candidate.title,
                    description = candidate.description,
                    imageUrl = null,
                    sourceUrl = candidate.sourceUrl,
                    sourceName = candidate.sourceName,
                ),
                title = candidate.title,
                date = startLocal.toLocalDate(),
                startTime = startLocal.toLocalTime().format(HH_MM_FORMATTER),
                endTime = endLocal?.toLocalTime()?.format(HH_MM_FORMATTER),
                timezone = zone.id,
                venueName = candidate.venueName,
                address = null,
                geo = geo,
                costLabel = candidate.displayCost,
                sourceType = SourceType.EXTERNAL,
                sourceUrl = candidate.sourceUrl,
                sourceName = candidate.sourceName,
                notes = null,
                sortOrder = nextSortOrder,
                isFixed = false,
            )
            when (result) {
                is DomainResult.Success -> {
                    nextSortOrder++
                    _uiState.update {
                        it.copy(
                            savingCandidateId = null,
                            savedCandidateIds = it.savedCandidateIds + candidate.candidateId,
                            transientMessage = "Added to your trip.",
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(savingCandidateId = null, transientMessage = "Couldn't add that event — try again.")
                }
            }
        }
    }

    private companion object {
        const val CACHE_PHASE_MS = 600L
        const val SEARCH_PHASE_MS = 1800L
        const val STRUCTURING_PHASE_MS = 1600L
        val HH_MM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
