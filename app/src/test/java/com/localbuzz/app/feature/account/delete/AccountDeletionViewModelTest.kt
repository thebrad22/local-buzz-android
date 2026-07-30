package com.localbuzz.app.feature.account.delete

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BusinessDispositionChoice
import com.localbuzz.app.domain.usecase.account.InitiateAccountDeletionUseCase
import com.localbuzz.app.feature.account.FakeAccountDeletionRepository
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.testBusiness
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
class AccountDeletionViewModelTest {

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
        accountDeletionRepository: FakeAccountDeletionRepository = FakeAccountDeletionRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ) = AccountDeletionViewModel(
        authRepository,
        accountDeletionRepository,
        InitiateAccountDeletionUseCase(accountDeletionRepository),
    )

    @Test
    fun `no owned businesses skips straight to reauthentication after the subscription step`() = runTest(dispatcher.scheduler) {
        val repository = FakeAccountDeletionRepository()
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ContinueFromExplanation)
        viewModel.onAction(AccountDeletionUiAction.SubscriptionWarningAcknowledged(true))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromSubscription)

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.REAUTHENTICATION)
    }

    @Test
    fun `cannot leave the subscription step without acknowledging it`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ContinueFromExplanation)
        viewModel.onAction(AccountDeletionUiAction.ContinueFromSubscription)

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.SUBSCRIPTION)
    }

    @Test
    fun `owned businesses route through the business disposition step and block until every one is chosen`() = runTest(dispatcher.scheduler) {
        val repository = FakeAccountDeletionRepository().apply {
            ownedBusinessesResult = DomainResult.Success(listOf(testBusiness(id = "biz-1"), testBusiness(id = "biz-2")))
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ContinueFromExplanation)
        viewModel.onAction(AccountDeletionUiAction.SubscriptionWarningAcknowledged(true))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromSubscription)

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.BUSINESS_DISPOSITION)

        // Only one of two businesses dispositioned — must not silently orphan the other.
        viewModel.onAction(AccountDeletionUiAction.BusinessDispositionChanged("biz-1", BusinessDispositionChoice.DEACTIVATE))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromBusinessDisposition)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.BUSINESS_DISPOSITION)

        // A transfer choice with no target uid is also incomplete.
        viewModel.onAction(AccountDeletionUiAction.BusinessDispositionChanged("biz-2", BusinessDispositionChoice.TRANSFER))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromBusinessDisposition)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.BUSINESS_DISPOSITION)

        viewModel.onAction(AccountDeletionUiAction.BusinessTransferTargetChanged("biz-2", "recipient-uid"))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromBusinessDisposition)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.REAUTHENTICATION)
    }

    @Test
    fun `back step from reauthentication returns to business disposition only when businesses exist`() = runTest(dispatcher.scheduler) {
        val repository = FakeAccountDeletionRepository().apply {
            ownedBusinessesResult = DomainResult.Success(listOf(testBusiness(id = "biz-1")))
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(AccountDeletionUiAction.ContinueFromExplanation)
        viewModel.onAction(AccountDeletionUiAction.SubscriptionWarningAcknowledged(true))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromSubscription)
        viewModel.onAction(AccountDeletionUiAction.BusinessDispositionChanged("biz-1", BusinessDispositionChoice.DEACTIVATE))
        viewModel.onAction(AccountDeletionUiAction.ContinueFromBusinessDisposition)

        viewModel.onAction(AccountDeletionUiAction.BackStep)

        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.BUSINESS_DISPOSITION)
    }

    @Test
    fun `email reauthentication failure keeps the user on that step with an error`() = runTest(dispatcher.scheduler) {
        val authRepository = FakeAuthRepository().apply {
            reauthenticateWithEmailResult = DomainResult.Failure(DomainError.InvalidCredentials)
        }
        val viewModel = buildViewModel(authRepository = authRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ReauthPasswordChanged("wrong-password"))
        viewModel.onAction(AccountDeletionUiAction.ReauthenticateWithEmail)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.reauthCompleted).isFalse()
        assertThat(viewModel.uiState.value.reauthError).isNotNull()

        viewModel.onAction(AccountDeletionUiAction.ContinueFromReauthentication)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.EXPLANATION)
    }

    @Test
    fun `successful reauthentication unlocks the final confirmation step`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ReauthPasswordChanged("correct-password"))
        viewModel.onAction(AccountDeletionUiAction.ReauthenticateWithEmail)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.reauthCompleted).isTrue()

        viewModel.onAction(AccountDeletionUiAction.ContinueFromReauthentication)
        assertThat(viewModel.uiState.value.currentStep).isEqualTo(DeletionStep.FINAL_CONFIRMATION)
    }

    @Test
    fun `final deletion requires the exact confirmation phrase, not just any non-empty tap`() = runTest(dispatcher.scheduler) {
        val repository = FakeAccountDeletionRepository()
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ReauthenticateWithEmail)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(AccountDeletionUiAction.ContinueFromReauthentication)

        viewModel.onAction(AccountDeletionUiAction.FinalConfirmationTextChanged("delete"))
        viewModel.onAction(AccountDeletionUiAction.ConfirmDeletion)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.submitSucceeded).isFalse()
        assertThat(repository.requestDeletionCalls).isEmpty()

        viewModel.onAction(AccountDeletionUiAction.FinalConfirmationTextChanged("DELETE"))
        viewModel.onAction(AccountDeletionUiAction.ConfirmDeletion)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.submitSucceeded).isTrue()
        assertThat(repository.requestDeletionCalls).hasSize(1)
    }

    @Test
    fun `a submission failure surfaces an error instead of a false success`() = runTest(dispatcher.scheduler) {
        val repository = FakeAccountDeletionRepository().apply {
            requestDeletionResult = DomainResult.Failure(DomainError.Network)
        }
        val viewModel = buildViewModel(repository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountDeletionUiAction.ReauthenticateWithEmail)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(AccountDeletionUiAction.ContinueFromReauthentication)
        viewModel.onAction(AccountDeletionUiAction.FinalConfirmationTextChanged("DELETE"))
        viewModel.onAction(AccountDeletionUiAction.ConfirmDeletion)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.submitSucceeded).isFalse()
        assertThat(viewModel.uiState.value.submitError).isNotNull()
    }
}
