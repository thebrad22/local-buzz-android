package com.localbuzz.app.feature.trips.detail

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.core.itinerary.testTripItem
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.usecase.trips.ReorderTripItemsUseCase
import com.localbuzz.app.feature.trips.FakeTripRepository
import com.localbuzz.app.feature.trips.TripDetailRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TripDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(repository: FakeTripRepository, tripId: String = "trip-1") = TripDetailViewModel(
        SavedStateHandle(mapOf("tripId" to tripId)),
        repository,
        ReorderTripItemsUseCase(repository),
    )

    @Test
    fun `groups items into day sections and surfaces conflicts`() = runTest(dispatcher.scheduler) {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(
                trip.id,
                listOf(
                    testTripItem("a", startTime = "18:00", endTime = "20:00"),
                    testTripItem("b", startTime = "19:00", endTime = "21:00"),
                ),
            )
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.days).hasSize(1)
        assertThat(state.days.single().items).hasSize(2)
        assertThat(state.days.single().items.any { it.conflicts.isNotEmpty() }).isTrue()
    }

    @Test
    fun `blocking conflicts set hasBlockingConflicts`() = runTest(dispatcher.scheduler) {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(testTripItem("a", startTime = "20:00", endTime = "18:00")))
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.hasBlockingConflicts).isTrue()
    }

    @Test
    fun `unscheduled items land in their own bucket, not a day section`() = runTest(dispatcher.scheduler) {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(testTripItem("floating", date = null)))
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.unscheduledItems.map { it.item.id }).containsExactly("floating")
        assertThat(viewModel.uiState.value.days.single().items).isEmpty()
    }

    @Test
    fun `move up swaps the item earlier within its day via a single batched reorder`() = runTest(dispatcher.scheduler) {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(testTripItem("first", sortOrder = 0), testTripItem("second", sortOrder = 1)))
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripDetailUiAction.MoveItemUp("second"))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repository.batchUpdateSortOrdersCalls).hasSize(1)
        assertThat(repository.batchUpdateSortOrdersCalls.single()).containsExactly("second" to 0, "first" to 1).inOrder()
    }

    @Test
    fun `offline (cached) data sets isOffline`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            tripsFlow.value = DomainResult.Success(CachedValue(listOf(trip), true))
            itemsFlow(trip.id).value = DomainResult.Success(CachedValue(emptyList(), true))
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isOffline).isTrue()
    }

    @Test
    fun `deleting an item calls the repository only after confirmation`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(testTripItem("a")))
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripDetailUiAction.RequestDeleteItem("a"))
        assertThat(viewModel.uiState.value.pendingDeleteItemId).isEqualTo("a")

        viewModel.onAction(TripDetailUiAction.ConfirmDeleteItem)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.pendingDeleteItemId).isNull()
    }

    @Test
    fun `retry re-issues the load after a failure`() = runTest(dispatcher.scheduler) {
        val repository = FakeTripRepository()
        val viewModel = buildViewModel(repository, "missing-trip")
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.error).isNotNull()

        val trip = testTrip(id = "missing-trip")
        repository.seedTrip(trip)
        repository.tripsFlow.value = DomainResult.Success(CachedValue(listOf(trip), false))
        viewModel.onAction(TripDetailUiAction.Retry)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.trip).isNotNull()
    }
}
