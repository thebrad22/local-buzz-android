package com.localbuzz.app.feature.admin.verification

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.admin.VerificationReviewDecision
import com.localbuzz.app.feature.admin.FakeAdminRepository
import com.localbuzz.app.feature.admin.testVerificationRequest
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
class VerificationDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(repo: FakeAdminRepository) =
        VerificationDetailViewModel(SavedStateHandle(mapOf("requestId" to "req-1")), repo)

    @Test
    fun `loads the request on init`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { verificationRequestResult = DomainResult.Success(testVerificationRequest(id = "req-1")) }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.request?.id).isEqualTo("req-1")
    }

    @Test
    fun `approve sends the APPROVED decision and completes on success`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository()
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.approve("looks good")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repo.lastReviewDecision).isEqualTo(VerificationReviewDecision.APPROVED)
        assertThat(viewModel.uiState.value.didComplete).isTrue()
    }

    @Test
    fun `reject sends the REJECTED decision`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository()
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.reject("insufficient evidence")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repo.lastReviewDecision).isEqualTo(VerificationReviewDecision.REJECTED)
    }

    @Test
    fun `review failure surfaces an error and does not complete`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply { reviewBusinessVerificationResult = DomainResult.Failure(DomainError.BackendUnavailable) }
        val viewModel = buildViewModel(repo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.approve("")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didComplete).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }
}
