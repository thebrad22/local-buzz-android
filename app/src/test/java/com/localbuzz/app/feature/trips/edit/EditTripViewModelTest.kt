package com.localbuzz.app.feature.trips.edit

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.feature.trips.FakeTripRepository
import com.localbuzz.app.feature.trips.TripEditRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditTripViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun handleFor(tripId: String) = SavedStateHandle(mapOf("tripId" to tripId))

    @Test
    fun `loads the existing trip's fields`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = EditTripViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.name).isEqualTo(trip.name)
        assertThat(viewModel.uiState.value.startDate).isEqualTo(trip.startDate)
    }

    @Test
    fun `a missing trip surfaces a load error`() = runTest(dispatcher.scheduler) {
        val repo = FakeTripRepository()
        val viewModel = EditTripViewModel(handleFor("missing"), repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.loadError).isTrue()
    }

    @Test
    fun `saving with a blank name is rejected before calling the repository`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = EditTripViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditTripUiAction.NameChanged(""))
        viewModel.onAction(EditTripUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.fieldErrors).containsKey("name")
        assertThat(viewModel.uiState.value.didSave).isFalse()
    }

    @Test
    fun `archiving toggles status between ACTIVE and ARCHIVED`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = EditTripViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditTripUiAction.ArchiveToggled)
        assertThat(viewModel.uiState.value.status).isEqualTo(TripStatus.ARCHIVED)
        viewModel.onAction(EditTripUiAction.ArchiveToggled)
        assertThat(viewModel.uiState.value.status).isEqualTo(TripStatus.ACTIVE)
    }

    @Test
    fun `delete requires confirmation, then calls the repository`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip); deleteTripResult = DomainResult.Success(Unit) }
        val viewModel = EditTripViewModel(handleFor(trip.id), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EditTripUiAction.RequestDelete)
        assertThat(viewModel.uiState.value.pendingDelete).isTrue()

        viewModel.onAction(EditTripUiAction.ConfirmDelete)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didDelete).isTrue()
    }
}
