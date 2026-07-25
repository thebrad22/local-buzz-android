package com.localbuzz.app.feature.admin.dashboard

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.admin.AdminDashboardCounters
import com.localbuzz.app.feature.admin.FakeAdminRepository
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
class AdminDashboardViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `loads dashboard counters on init`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            dashboardResult = DomainResult.Success(AdminDashboardCounters(3, 5, 2, 1, 0, false, null))
        }
        val viewModel = AdminDashboardViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.counters?.pendingVerificationCount).isEqualTo(3)
        assertThat(viewModel.uiState.value.counters?.openReportCount).isEqualTo(5)
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }

    @Test
    fun `failure surfaces an error message, not a crash`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { dashboardResult = DomainResult.Failure(DomainError.BackendUnavailable) }
        val viewModel = AdminDashboardViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.counters).isNull()
    }

    @Test
    fun `refresh re-issues the load`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { dashboardResult = DomainResult.Failure(DomainError.Offline) }
        val viewModel = AdminDashboardViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        repo.dashboardResult = DomainResult.Success(AdminDashboardCounters(0, 0, 0, 0, 0, true, null))
        viewModel.refresh()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNull()
        assertThat(viewModel.uiState.value.counters?.maintenanceEnabled).isTrue()
    }
}
