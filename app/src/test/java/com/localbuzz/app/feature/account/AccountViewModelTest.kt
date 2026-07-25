package com.localbuzz.app.feature.account

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.auth.SessionCoordinator
import com.localbuzz.app.core.billing.revenuecat.FakeRevenueCatClient
import com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator
import com.localbuzz.app.data.repository.FakeDispatcherProvider
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun entitlementRepository(client: FakeRevenueCatClient = FakeRevenueCatClient()): RevenueCatEntitlementRepository {
        client.customerInfoResult = com.localbuzz.app.core.billing.revenuecat.RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        val coordinator = RevenueCatIdentityCoordinator(
            context = context,
            client = client,
            authRepository = com.localbuzz.app.core.billing.revenuecat.FakeAuthStateAuthRepository(initial = AuthState.SignedOut),
            publicApiKey = "test_key",
            dispatcherProvider = FakeDispatcherProvider(),
        )
        return RevenueCatEntitlementRepository(
            client = client,
            identityCoordinator = coordinator,
            publicApiKey = "test_key",
            isDebugMenuEnabled = false,
            dispatcherProvider = FakeDispatcherProvider(),
        )
    }

    private fun buildViewModel(
        accountRepository: FakeAccountRepository = FakeAccountRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
        entitlementRepo: RevenueCatEntitlementRepository = entitlementRepository(),
        onboardingDraftStore: FakeOnboardingDraftStore = FakeOnboardingDraftStore(),
    ) = AccountViewModel(
        accountRepository = accountRepository,
        authRepository = authRepository,
        entitlementRepository = entitlementRepo,
        sessionCoordinator = SessionCoordinator(authRepository, onboardingDraftStore),
    )

    @Test
    fun `loads account summary into ui state`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.displayName).isEqualTo("Jordan")
        assertThat(viewModel.uiState.value.approximateAreaLabel).isEqualTo("Denver, CO")
    }

    @Test
    fun `failure to load summary surfaces an error message`() = runTest(dispatcher.scheduler) {
        val accountRepository = FakeAccountRepository().apply {
            accountSummaryFlow.value = DomainResult.Failure(DomainError.Offline)
        }
        val viewModel = buildViewModel(accountRepository = accountRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    @Test
    fun `sign out flow clears the onboarding draft and marks didSignOut`() = runTest(dispatcher.scheduler) {
        val onboardingDraftStore = FakeOnboardingDraftStore()
        val viewModel = buildViewModel(onboardingDraftStore = onboardingDraftStore)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountUiAction.SignOutRequested)
        assertThat(viewModel.uiState.value.isSignOutDialogVisible).isTrue()

        viewModel.onAction(AccountUiAction.SignOutConfirmed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSignOut).isTrue()
        assertThat(onboardingDraftStore.clearedUids).contains("uid-1")
    }

    @Test
    fun `sign out dismissed hides the dialog without signing out`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(AccountUiAction.SignOutRequested)
        viewModel.onAction(AccountUiAction.SignOutDismissed)

        assertThat(viewModel.uiState.value.isSignOutDialogVisible).isFalse()
        assertThat(viewModel.uiState.value.didSignOut).isFalse()
    }
}
