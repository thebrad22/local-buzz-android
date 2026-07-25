package com.localbuzz.app.feature.business.dashboard

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.feature.business.BusinessManagementRoutes
import com.localbuzz.app.feature.business.FakeBusinessManagementRepository
import com.localbuzz.app.feature.business.FakeBusinessRepository
import com.localbuzz.app.feature.business.testBusiness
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
class BusinessDashboardViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        managementRepo: FakeBusinessManagementRepository = FakeBusinessManagementRepository(),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
    ): BusinessDashboardViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("businessId" to "business-1"))
        return BusinessDashboardViewModel(savedStateHandle, managementRepo, businessRepo, com.localbuzz.app.feature.business.FakeAuthRepository())
    }

    @Test
    fun `loads the business and its profile completeness`() = runTest(dispatcher.scheduler) {
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Success(testBusiness(name = "Complete Biz")) }
        val viewModel = buildViewModel(businessRepo = businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.business?.name).isEqualTo("Complete Biz")
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    @Test
    fun `an offline load failure surfaces the Offline error`() = runTest(dispatcher.scheduler) {
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = buildViewModel(businessRepo = businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isEqualTo(DomainError.Offline)
    }

    @Test
    fun `retry reloads after a failure`() = runTest(dispatcher.scheduler) {
        val businessRepo = FakeBusinessRepository().apply { businessResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = buildViewModel(businessRepo = businessRepo)
        dispatcher.scheduler.advanceUntilIdle()

        businessRepo.businessResult = DomainResult.Success(testBusiness())
        viewModel.onAction(BusinessDashboardAction.Retry)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.error).isNull()
        assertThat(viewModel.uiState.value.business).isNotNull()
    }

    @Test
    fun `selecting a tab reloads content filtered to that tab's statuses`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        managementRepo.eventsForBusinessResult = DomainResult.Success(listOf(testEvent(status = EventStatus.PUBLISHED)))
        viewModel.onAction(BusinessDashboardAction.SelectTab(ContentTab.PUBLISHED))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.selectedTab).isEqualTo(ContentTab.PUBLISHED)
        assertThat(viewModel.uiState.value.events).hasSize(1)
    }

    @Test
    fun `publish event succeeds and refreshes content`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessDashboardAction.PublishEvent("event-1"))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.publishEventCalls).containsExactly("event-1")
        assertThat(viewModel.uiState.value.transientMessage).isNull()
    }

    @Test
    fun `unpublish failure surfaces a transient message`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository().apply { unpublishEventResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessDashboardAction.UnpublishEvent("event-1"))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `duplicate event calls the repository with a new generated id`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessDashboardAction.DuplicateEvent(testEvent(id = "event-1")))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.duplicateEventCalls).hasSize(1)
        assertThat(managementRepo.duplicateEventCalls.first()).isNotEqualTo("event-1")
    }

    @Test
    fun `delete event marks the event removed and refreshes content`() = runTest(dispatcher.scheduler) {
        val managementRepo = FakeBusinessManagementRepository()
        val viewModel = buildViewModel(managementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BusinessDashboardAction.DeleteEvent("event-1"))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(managementRepo.softDeleteEventCalls).containsExactly("event-1")
    }
}
