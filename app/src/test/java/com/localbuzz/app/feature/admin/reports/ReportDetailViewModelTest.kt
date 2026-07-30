package com.localbuzz.app.feature.admin.reports

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.usecase.admin.ReportResolutionAction
import com.localbuzz.app.feature.admin.FakeAdminRepository
import com.localbuzz.app.feature.admin.testReport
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
class ReportDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(repo: FakeAdminRepository) =
        ReportDetailViewModel(SavedStateHandle(mapOf("reportId" to "report-1")), repo)

    @Test
    fun `loads the report on init`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { reportResult = com.localbuzz.app.domain.error.DomainResult.Success(testReport(id = "report-1")) }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.report?.id).isEqualTo("report-1")
    }

    @Test
    fun `dismiss sends the dismiss action`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository()
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.resolve(ReportResolutionAction.DISMISS, "not a violation")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repo.lastResolveReportAction).isEqualTo(ReportResolutionAction.DISMISS)
        assertThat(viewModel.uiState.value.didComplete).isTrue()
    }

    @Test
    fun `suspend_user only forwards confirmSelfSuspension for that specific action`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository()
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.resolve(ReportResolutionAction.SUSPEND_USER, "repeat offender", confirmSelfSuspension = true)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(repo.lastResolveReportConfirmSelfSuspension).isTrue()

        viewModel.resolve(ReportResolutionAction.DISMISS, "")
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(repo.lastResolveReportConfirmSelfSuspension).isNull()
    }

    @Test
    fun `isSelf is true when the reported user is the signed-in admin`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            reportResult = com.localbuzz.app.domain.error.DomainResult.Success(
                testReport(entityType = ReportEntityType.USER, entityId = "admin-1"),
            )
        }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isSelf).isTrue()
    }

    @Test
    fun `isSelf is false for a user report on someone else`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            reportResult = com.localbuzz.app.domain.error.DomainResult.Success(
                testReport(entityType = ReportEntityType.USER, entityId = "other-uid"),
            )
        }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isSelf).isFalse()
    }

    @Test
    fun `requestResolve on suspend_user against another account resolves immediately without confirmation`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            reportResult = com.localbuzz.app.domain.error.DomainResult.Success(
                testReport(entityType = ReportEntityType.USER, entityId = "other-uid"),
            )
        }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.requestResolve(ReportResolutionAction.SUSPEND_USER, "repeat offender")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.showSelfSuspensionConfirmation).isFalse()
        assertThat(viewModel.uiState.value.didComplete).isTrue()
    }

    @Test
    fun `requestResolve on suspend_user against the caller's own account requires confirmation first`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            reportResult = com.localbuzz.app.domain.error.DomainResult.Success(
                testReport(entityType = ReportEntityType.USER, entityId = "admin-1"),
            )
        }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.requestResolve(ReportResolutionAction.SUSPEND_USER, "repeat offender")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.showSelfSuspensionConfirmation).isTrue()
        assertThat(viewModel.uiState.value.didComplete).isFalse()
        assertThat(repo.lastResolveReportAction).isNull()

        viewModel.resolve(ReportResolutionAction.SUSPEND_USER, "repeat offender", confirmSelfSuspension = true)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repo.lastResolveReportConfirmSelfSuspension).isTrue()
        assertThat(viewModel.uiState.value.didComplete).isTrue()
    }

    @Test
    fun `requestResolve on a non-suspend action against the caller's own user report never asks for confirmation`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            reportResult = com.localbuzz.app.domain.error.DomainResult.Success(
                testReport(entityType = ReportEntityType.USER, entityId = "admin-1"),
            )
        }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.requestResolve(ReportResolutionAction.DISMISS, "not a violation")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.showSelfSuspensionConfirmation).isFalse()
        assertThat(viewModel.uiState.value.didComplete).isTrue()
    }
}
