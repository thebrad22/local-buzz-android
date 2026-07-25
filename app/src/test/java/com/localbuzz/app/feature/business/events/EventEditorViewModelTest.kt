package com.localbuzz.app.feature.business.events

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.feature.business.FakeAuthRepository
import com.localbuzz.app.feature.business.FakeBusinessManagementRepository
import com.localbuzz.app.feature.business.FakeEventRepository
import com.localbuzz.app.feature.business.FakeGeocodingRepository
import com.localbuzz.app.feature.business.testEvent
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
class EventEditorViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildCreateViewModel(
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        eventRepo: FakeEventRepository = FakeEventRepository(),
    ): EventEditorViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("businessId" to "business-1"))
        return EventEditorViewModel(savedStateHandle, managementRepo, eventRepo, FakeGeocodingRepository(), FakeAuthRepository())
    }

    private fun buildEditViewModel(
        eventId: String = "event-1",
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        eventRepo: FakeEventRepository = FakeEventRepository(),
    ): EventEditorViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("businessId" to "business-1", "eventId" to eventId))
        return EventEditorViewModel(savedStateHandle, managementRepo, eventRepo, FakeGeocodingRepository(), FakeAuthRepository())
    }

    @Test
    fun `create mode starts with no fields loaded and is not edit mode`() = runTest(dispatcher.scheduler) {
        val viewModel = buildCreateViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEditMode).isFalse()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.title).isEmpty()
    }

    @Test
    fun `edit mode hydrates fields from the existing event`() = runTest(dispatcher.scheduler) {
        val eventRepo = FakeEventRepository().apply { eventResult = DomainResult.Success(testEvent(title = "Existing Event")) }
        val viewModel = buildEditViewModel(eventRepo = eventRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEditMode).isTrue()
        assertThat(viewModel.uiState.value.title).isEqualTo("Existing Event")
    }

    @Test
    fun `save draft rejects a blank title`() = runTest(dispatcher.scheduler) {
        val viewModel = buildCreateViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.SaveDraft)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.fieldErrors).isNotEmpty()
    }

    @Test
    fun `repeated save draft never creates a second document — first call creates, later calls update`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildCreateViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.TitleChanged("Farmers Market"))
        viewModel.onAction(EventEditorAction.StartAtChanged(1_800_000_000L))
        viewModel.onAction(EventEditorAction.SaveDraft)
        dispatcher.scheduler.advanceUntilIdle()
        val generatedId = managementRepo.createEventDraftCalls.single()

        // A retried save (e.g. after a network interruption) must not create a second document —
        // once created, every later save is an update against the same client-generated id.
        viewModel.onAction(EventEditorAction.SaveDraft)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.createEventDraftCalls).containsExactly(generatedId)
    }

    @Test
    fun `publish saves first then publishes, and updates status on success`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildCreateViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.TitleChanged("Farmers Market"))
        viewModel.onAction(EventEditorAction.StartAtChanged(1_800_000_000L))
        viewModel.onAction(EventEditorAction.Publish)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.createEventDraftCalls).hasSize(1)
        assertThat(managementRepo.publishEventCalls).hasSize(1)
        assertThat(viewModel.uiState.value.status).isEqualTo(EventStatus.PUBLISHED)
    }

    @Test
    fun `publish failure during save never calls publishEvent`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply { createEventDraftResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = buildCreateViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.TitleChanged("Farmers Market"))
        viewModel.onAction(EventEditorAction.StartAtChanged(1_800_000_000L))
        viewModel.onAction(EventEditorAction.Publish)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.publishEventCalls).isEmpty()
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `unpublish calls the repository for the working event`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val eventRepo = FakeEventRepository().apply { eventResult = DomainResult.Success(testEvent(status = EventStatus.PUBLISHED)) }
        val viewModel = buildEditViewModel(managementRepo = managementRepo, eventRepo = eventRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.Unpublish)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.unpublishEventResult).isInstanceOf(DomainResult.Success::class.java)
    }

    @Test
    fun `duplicate creates a new event with a different id from the source`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val eventRepo = FakeEventRepository().apply { eventResult = DomainResult.Success(testEvent(id = "event-1")) }
        val viewModel = buildEditViewModel(eventRepo = eventRepo, managementRepo = managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.Duplicate)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.duplicateEventCalls).hasSize(1)
        assertThat(managementRepo.duplicateEventCalls.first()).isNotEqualTo("event-1")
        assertThat(viewModel.uiState.value.duplicatedEventId).isEqualTo(managementRepo.duplicateEventCalls.first())
    }

    @Test
    fun `soft delete marks didDelete true on success`() = runTest(dispatcher.scheduler) {
        val eventRepo = FakeEventRepository().apply { eventResult = DomainResult.Success(testEvent()) }
        val viewModel = buildEditViewModel(eventRepo = eventRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventEditorAction.SoftDelete)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didDelete).isTrue()
    }

    @Test
    fun `an offline load failure surfaces the Offline error and retry recovers`() = runTest(dispatcher.scheduler) {
        val eventRepo = FakeEventRepository().apply { eventResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = buildEditViewModel(eventRepo = eventRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isEqualTo(DomainError.Offline)

        eventRepo.eventResult = DomainResult.Success(testEvent())
        viewModel.onAction(EventEditorAction.Retry)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isNull()
    }
}
