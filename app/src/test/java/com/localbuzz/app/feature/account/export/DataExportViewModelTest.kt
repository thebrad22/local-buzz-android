package com.localbuzz.app.feature.account.export

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.DataExportStatus
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.FakeDataExportRepository
import com.localbuzz.app.feature.account.testDataExportRequest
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
class DataExportViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(
        dataExportRepository: FakeDataExportRepository = FakeDataExportRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ) = DataExportViewModel(authRepository, dataExportRepository)

    @Test
    fun `loads existing export history, most recent first`() = runTest(dispatcher.scheduler) {
        val repository = FakeDataExportRepository().apply {
            exportRequestsFlow.value = DomainResult.Success(
                listOf(testDataExportRequest(id = "export-2", status = DataExportStatus.READY)),
            )
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.latestRequest?.id).isEqualTo("export-2")
    }

    @Test
    fun `requesting an export calls the repository and clears the requesting flag`() = runTest(dispatcher.scheduler) {
        val repository = FakeDataExportRepository()
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(DataExportUiAction.RequestExport)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repository.requestExportCallCount).isEqualTo(1)
        assertThat(viewModel.uiState.value.isRequesting).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }

    @Test
    fun `a failed export request surfaces an error`() = runTest(dispatcher.scheduler) {
        val repository = FakeDataExportRepository().apply {
            requestExportResult = DomainResult.Failure(DomainError.Network)
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(DataExportUiAction.RequestExport)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    @Test
    fun `download resolves a fresh short-lived URL on demand`() = runTest(dispatcher.scheduler) {
        val repository = FakeDataExportRepository().apply {
            getDownloadUrlResult = DomainResult.Success("https://example.com/signed-download")
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(DataExportUiAction.DownloadRequested("export-1"))
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.downloadUrlToOpen).isEqualTo("https://example.com/signed-download")
        assertThat(viewModel.uiState.value.requestIdResolvingDownload).isNull()

        viewModel.onAction(DataExportUiAction.DownloadUrlOpened)
        assertThat(viewModel.uiState.value.downloadUrlToOpen).isNull()
    }

    @Test
    fun `deleting a generated export requires confirmation`() = runTest(dispatcher.scheduler) {
        val repository = FakeDataExportRepository()
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(DataExportUiAction.DeleteRequested("export-1"))
        assertThat(viewModel.uiState.value.pendingDeleteRequestId).isEqualTo("export-1")

        viewModel.onAction(DataExportUiAction.DeleteDismissed)
        assertThat(viewModel.uiState.value.pendingDeleteRequestId).isNull()

        viewModel.onAction(DataExportUiAction.DeleteRequested("export-1"))
        viewModel.onAction(DataExportUiAction.DeleteConfirmed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.pendingDeleteRequestId).isNull()
    }
}
