package com.localbuzz.app.feature.trips.map

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.core.itinerary.testTripItem
import com.localbuzz.app.domain.model.GeoLocation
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
class TripMapViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun handleFor(tripId: String) = SavedStateHandle(mapOf("tripId" to tripId))

    @Test
    fun `markers only include items with coordinates`() = runTest(dispatcher.scheduler) {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val repo = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(trip.id, listOf(testTripItem("with-geo", geo = GeoLocation(39.7, -104.9)), testTripItem("no-geo", geo = null)))
        }
        val viewModel = TripMapViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.markers.map { it.id }).containsExactly("with-geo")
    }

    @Test
    fun `selecting a day filters the item scope`() = runTest(dispatcher.scheduler) {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 2))
        val repo = FakeTripRepository().apply {
            seedTrip(trip)
            seedItems(
                trip.id,
                listOf(
                    testTripItem("day1", date = LocalDate.of(2026, 8, 1), geo = GeoLocation(39.7, -104.9)),
                    testTripItem("day2", date = LocalDate.of(2026, 8, 2), geo = GeoLocation(39.8, -105.0)),
                ),
            )
        }
        val viewModel = TripMapViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripMapUiAction.DaySelected(LocalDate.of(2026, 8, 1)))

        assertThat(viewModel.uiState.value.itemsForSelectedScope.map { it.id }).containsExactly("day1")
    }

    @Test
    fun `toggling list view flips showList`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = TripMapViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(TripMapUiAction.ToggleListView)
        assertThat(viewModel.uiState.value.showList).isTrue()
    }
}
