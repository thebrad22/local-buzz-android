package com.localbuzz.app.feature.trips.itemeditor

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.core.itinerary.testTripItem
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.TripItemType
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

@OptIn(ExperimentalCoroutinesApi::class)
class ItemEditorViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `create mode defaults the date to the trip's start date`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = ItemEditorViewModel(SavedStateHandle(mapOf("tripId" to trip.id)), repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEditMode).isFalse()
        assertThat(viewModel.uiState.value.date).isEqualTo(trip.startDate)
    }

    @Test
    fun `edit mode loads the existing item and locks fact fields for a LOCAL_EVENT item`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val eventItem = testTripItem("item-1", title = "Concert").copy(type = TripItemType.LOCAL_EVENT, eventId = "event-1")
        val repo = FakeTripRepository().apply {
            seedTrip(trip)
            itemsById["item-1"] = eventItem
        }
        val viewModel = ItemEditorViewModel(SavedStateHandle(mapOf("tripId" to trip.id, "itemId" to "item-1")), repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEditMode).isTrue()
        assertThat(viewModel.uiState.value.isFactLocked).isTrue()
        assertThat(viewModel.uiState.value.title).isEqualTo("Concert")
    }

    @Test
    fun `blank title blocks save with a field error`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip) }
        val viewModel = ItemEditorViewModel(SavedStateHandle(mapOf("tripId" to trip.id)), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(ItemEditorUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.fieldErrors).containsKey("title")
        assertThat(viewModel.uiState.value.didSave).isFalse()
    }

    @Test
    fun `a valid custom item saves successfully`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val repo = FakeTripRepository().apply { seedTrip(trip); createTripItemResult = DomainResult.Success("new-item") }
        val viewModel = ItemEditorViewModel(SavedStateHandle(mapOf("tripId" to trip.id)), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(ItemEditorUiAction.TitleChanged("Dinner"))
        viewModel.onAction(ItemEditorUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSave).isTrue()
    }

    @Test
    fun `delete requires confirmation before calling the repository`() = runTest(dispatcher.scheduler) {
        val trip = testTrip()
        val item = testTripItem("item-1")
        val repo = FakeTripRepository().apply { seedTrip(trip); itemsById["item-1"] = item; deleteTripItemResult = DomainResult.Success(Unit) }
        val viewModel = ItemEditorViewModel(SavedStateHandle(mapOf("tripId" to trip.id, "itemId" to "item-1")), repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(ItemEditorUiAction.RequestDelete)
        assertThat(viewModel.uiState.value.pendingDelete).isTrue()
        assertThat(viewModel.uiState.value.didDelete).isFalse()

        viewModel.onAction(ItemEditorUiAction.ConfirmDelete)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didDelete).isTrue()
    }
}
