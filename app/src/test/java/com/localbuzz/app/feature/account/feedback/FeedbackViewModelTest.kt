package com.localbuzz.app.feature.account.feedback

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.FeedbackCategory
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.FakePrivacyRepository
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
class FeedbackViewModelTest {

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
        privacyRepository: FakePrivacyRepository = FakePrivacyRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ) = FeedbackViewModel(authRepository, privacyRepository)

    @Test
    fun `cannot submit with a blank subject or details`() = runTest(dispatcher.scheduler) {
        val privacyRepository = FakePrivacyRepository()
        val viewModel = buildViewModel(privacyRepository)

        viewModel.onAction(FeedbackUiAction.SubjectChanged(""))
        viewModel.onAction(FeedbackUiAction.DetailsChanged("Some details"))
        assertThat(viewModel.uiState.value.canSubmit).isFalse()

        viewModel.onAction(FeedbackUiAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(privacyRepository.submittedSubjects).isEmpty()
    }

    @Test
    fun `valid submission trims fields and calls the repository`() = runTest(dispatcher.scheduler) {
        val privacyRepository = FakePrivacyRepository()
        val viewModel = buildViewModel(privacyRepository)

        viewModel.onAction(FeedbackUiAction.CategorySelected(FeedbackCategory.BUG_REPORT))
        viewModel.onAction(FeedbackUiAction.SubjectChanged("  App crashed  "))
        viewModel.onAction(FeedbackUiAction.DetailsChanged("  It crashed on launch  "))
        viewModel.onAction(FeedbackUiAction.DiagnosticConsentChanged(true))

        assertThat(viewModel.uiState.value.canSubmit).isTrue()

        viewModel.onAction(FeedbackUiAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(privacyRepository.submittedSubjects).containsExactly("App crashed")
        assertThat(viewModel.uiState.value.submitSucceeded).isTrue()
        assertThat(viewModel.uiState.value.isSubmitting).isFalse()
    }

    @Test
    fun `never attaches diagnostics without explicit consent`() = runTest(dispatcher.scheduler) {
        val privacyRepository = FakePrivacyRepository()
        val viewModel = buildViewModel(privacyRepository)

        viewModel.onAction(FeedbackUiAction.SubjectChanged("Subject"))
        viewModel.onAction(FeedbackUiAction.DetailsChanged("Details"))

        assertThat(viewModel.uiState.value.includeDiagnosticConsent).isFalse()

        viewModel.onAction(FeedbackUiAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.submitSucceeded).isTrue()
    }

    @Test
    fun `failed submission surfaces a dismissible error and does not mark success`() = runTest(dispatcher.scheduler) {
        val privacyRepository = FakePrivacyRepository().apply {
            submitFeedbackResult = DomainResult.Failure(DomainError.Network)
        }
        val viewModel = buildViewModel(privacyRepository)

        viewModel.onAction(FeedbackUiAction.SubjectChanged("Subject"))
        viewModel.onAction(FeedbackUiAction.DetailsChanged("Details"))
        viewModel.onAction(FeedbackUiAction.Submit)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.submitSucceeded).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        viewModel.onAction(FeedbackUiAction.ErrorShown)
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }
}
