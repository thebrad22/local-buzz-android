package com.localbuzz.app.feature.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.itinerary.ConflictDetector
import com.localbuzz.app.core.itinerary.TripConflictSeverity
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Per-trip item counts/next-activity/conflict indicators are computed with a
 * bounded concurrent fan-out of one-shot [TripRepository.getTripItems] calls
 * (mirrors `SavedViewModel`'s "concurrent fan-out entity resolution"
 * pattern from Chunk 6) rather than one live Firestore listener per trip
 * card — a user's trip count is small and this only re-runs when the trips
 * list itself changes, not on every item edit inside an already-open trip
 * (Trip detail owns its own live [TripRepository.observeTripItems] listener
 * for that).
 */
@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(TripsUiState(isSignedOut = uid == null))
    val uiState: StateFlow<TripsUiState> = _uiState.asStateFlow()

    init {
        observeTrips()
    }

    fun onAction(action: TripsUiAction) {
        when (action) {
            is TripsUiAction.TabSelected -> _uiState.update { it.copy(selectedTab = action.tab) }
            TripsUiAction.Retry -> observeTrips()
        }
    }

    private fun observeTrips() {
        val currentUid = uid ?: return
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            tripRepository.observeUserTrips(currentUid).collect { result ->
                when (result) {
                    is DomainResult.Success -> {
                        val trips = result.value.value.filter { it.status != TripStatus.DELETED }
                        val cards = buildCards(trips, result.value.isFromCache)
                        val today = LocalDate.now(clock)
                        val (archived, active) = cards.partition { it.trip.status == TripStatus.ARCHIVED }
                        val (past, upcoming) = active.partition { it.trip.endDate.isBefore(today) }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = null,
                                isOffline = result.value.isFromCache,
                                upcoming = upcoming.sortedBy { card -> card.trip.startDate },
                                past = past.sortedByDescending { card -> card.trip.startDate },
                                archived = archived.sortedByDescending { card -> card.trip.startDate },
                            )
                        }
                    }
                    is DomainResult.Failure -> _uiState.update { current ->
                        val hasAnyTrips = current.upcoming.isNotEmpty() || current.past.isNotEmpty() || current.archived.isNotEmpty()
                        if (hasAnyTrips) current else current.copy(isLoading = false, error = result.error)
                    }
                }
            }
        }
    }

    private suspend fun buildCards(trips: List<Trip>, isFromCache: Boolean): List<TripCardUiModel> = coroutineScope {
        trips.map { trip ->
            async {
                val items = (tripRepository.getTripItems(trip.id) as? DomainResult.Success)?.value.orEmpty()
                val hasConflict = ConflictDetector.detectConflicts(trip, items).any { it.severity != TripConflictSeverity.INFO }
                val plannedDays = items.mapNotNull { it.date }.distinct().size
                val totalDays = (ChronoUnit.DAYS.between(trip.startDate, trip.endDate) + 1).toInt()
                val today = LocalDate.now(clock)
                val next = items
                    .filter { it.date != null && !it.date.isBefore(today) }
                    .minWithOrNull(compareBy({ it.date }, { it.startTime ?: "24:00" }))
                TripCardUiModel(
                    trip = trip,
                    itemCount = items.size,
                    plannedDayCount = plannedDays,
                    totalDayCount = totalDays,
                    nextActivityLabel = next?.title,
                    hasConflict = hasConflict,
                    isFromCache = isFromCache,
                )
            }
        }.awaitAll()
    }
}
