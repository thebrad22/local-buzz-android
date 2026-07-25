package com.localbuzz.app.feature.trips.optimize

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.core.itinerary.testTripItem
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.trips.ApplyOptimizationProposalUseCase
import com.localbuzz.app.domain.usecase.trips.BasicItineraryOptimizer
import com.localbuzz.app.feature.trips.FakeTripRepository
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
class OptimizeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(repository: FakeTripRepository, tripId: String = "trip-1") = OptimizeViewModel(
        SavedStateHandle(mapOf("tripId" to tripId)),
        repository,
        BasicItineraryOptimizer(),
        ApplyOptimizationProposalUseCase(repository),
    )

    private fun setUpTripWithReorderableItems(repository: FakeTripRepository, tripId: String = "trip-1") {
        val trip = testTrip(id = tripId, startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        repository.seedTrip(trip)
        repository.seedItems(
            tripId,
            listOf(
                testTripItem("anchor", isFixed = true, sortOrder = 0, geo = GeoLocation(39.7392, -104.9903)),
                testTripItem("far", isFixed = false, sortOrder = 1, geo = GeoLocation(40.5, -105.5)),
                testTripItem("near", isFixed = false, sortOrder = 2, geo = GeoLocation(39.74, -104.99)),
            ),
        )
    }

    @Test
    fun `generates a proposal on load`() = runTest(dispatcher.scheduler) {
        val repository = FakeTripRepository()
        setUpTripWithReorderableItems(repository)
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.proposal).isNotNull()
        assertThat(viewModel.uiState.value.proposal!!.changes).isNotEmpty()
    }

    @Test
    fun `accept applies the proposal via a single batched write and marks didApply`() = runTest(dispatcher.scheduler) {
        val repository = FakeTripRepository()
        setUpTripWithReorderableItems(repository)
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(OptimizeUiAction.Accept)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didApply).isTrue()
        assertThat(viewModel.uiState.value.canUndo).isTrue()
        assertThat(repository.batchUpdateSortOrdersCalls).hasSize(1)
    }

    @Test
    fun `undo reverses a just-applied proposal back to the original order`() = runTest(dispatcher.scheduler) {
        val repository = FakeTripRepository()
        setUpTripWithReorderableItems(repository)
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()
        val originalOrders = repository.itemsById.mapValues { it.value.sortOrder }

        viewModel.onAction(OptimizeUiAction.Accept)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(OptimizeUiAction.Undo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didUndo).isTrue()
        assertThat(viewModel.uiState.value.canUndo).isFalse()
        assertThat(repository.itemsById.mapValues { it.value.sortOrder }).isEqualTo(originalOrders)
    }

    @Test
    fun `an already-optimal itinerary has an empty proposal`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repository = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(testTripItem("only", sortOrder = 0)))
        }
        val viewModel = buildViewModel(repository, trip.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.proposal!!.isEmpty).isTrue()
    }
}
