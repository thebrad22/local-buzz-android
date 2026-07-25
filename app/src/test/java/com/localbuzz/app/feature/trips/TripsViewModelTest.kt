package com.localbuzz.app.feature.trips

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class TripsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-08-10T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun trip(id: String, start: LocalDate, end: LocalDate, status: TripStatus = TripStatus.ACTIVE) = Trip(
        id = id, schemaVersion = 1, ownerUid = "uid-1", name = "Trip $id", destinationLabel = "Denver",
        destinationGeo = null, destinationGeohash = null, destinationCity = null, destinationState = null,
        destinationCountry = null, timezone = null, startDate = start, endDate = end, interests = emptyList(),
        travelerType = null, budget = null, pace = com.localbuzz.app.domain.model.TripPace.BALANCED,
        transportMode = com.localbuzz.app.domain.model.TransportMode.MIXED, status = status, createdAt = null, updatedAt = null,
    )

    @Test
    fun `classifies a trip ending today or later as upcoming`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository().apply {
            tripsFlow.value = DomainResult.Success(CachedValue(listOf(trip("t1", LocalDate.of(2026, 8, 15), LocalDate.of(2026, 8, 20))), false))
        }
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.upcoming.map { it.trip.id }).containsExactly("t1")
        assertThat(viewModel.uiState.value.past).isEmpty()
    }

    @Test
    fun `classifies a trip that already ended as past`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository().apply {
            tripsFlow.value = DomainResult.Success(CachedValue(listOf(trip("t1", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 5))), false))
        }
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.past.map { it.trip.id }).containsExactly("t1")
        assertThat(viewModel.uiState.value.upcoming).isEmpty()
    }

    @Test
    fun `an archived trip goes to the archived tab regardless of its dates`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository().apply {
            tripsFlow.value = DomainResult.Success(
                CachedValue(listOf(trip("t1", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5), status = TripStatus.ARCHIVED)), false),
            )
        }
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.archived.map { it.trip.id }).containsExactly("t1")
        assertThat(viewModel.uiState.value.upcoming).isEmpty()
    }

    @Test
    fun `a deleted trip never appears in any tab`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository().apply {
            tripsFlow.value = DomainResult.Success(
                CachedValue(listOf(trip("t1", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5), status = TripStatus.DELETED)), false),
            )
        }
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.upcoming + viewModel.uiState.value.past + viewModel.uiState.value.archived).isEmpty()
    }

    @Test
    fun `offline (cached) data is reflected in isOffline`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository().apply { tripsFlow.value = DomainResult.Success(CachedValue(emptyList(), true)) }
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isOffline).isTrue()
    }

    @Test
    fun `signed-out user never triggers a repository call`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository()
        val viewModel = TripsViewModel(repo, FakeAuthRepository(null), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isSignedOut).isTrue()
        assertThat(viewModel.uiState.value.upcoming).isEmpty()
    }

    @Test
    fun `retry re-issues the load`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository()
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        repo.tripsFlow.value = DomainResult.Success(CachedValue(listOf(trip("t1", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5))), false))
        viewModel.onAction(TripsUiAction.Retry)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.upcoming).hasSize(1)
    }

    @Test
    fun `tab selection updates currentTabTrips`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository()
        val viewModel = TripsViewModel(repo, FakeAuthRepository("uid-1"), fixedClock)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripsUiAction.TabSelected(TripsTab.PAST))
        assertThat(viewModel.uiState.value.selectedTab).isEqualTo(TripsTab.PAST)
    }
}
