package com.localbuzz.app.feature.subscription

import android.app.Activity
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.billing.revenuecat.FakeAuthStateAuthRepository
import com.localbuzz.app.core.billing.revenuecat.FakeRevenueCatClient
import com.localbuzz.app.core.billing.revenuecat.PurchaseOutcome
import com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator
import com.localbuzz.app.core.billing.revenuecat.RevenueCatOutcome
import com.localbuzz.app.core.billing.revenuecat.SubscriptionAnalyticsEvents
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.repository.FakeDispatcherProvider
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import com.localbuzz.app.domain.model.AuthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

private class FakeAnalyticsLogger : AnalyticsLogger {
    val loggedEvents = mutableListOf<String>()
    override fun logEvent(name: String, params: Map<String, String>) {
        loggedEvents += name
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubscriptionViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private lateinit var client: FakeRevenueCatClient
    private lateinit var analyticsLogger: FakeAnalyticsLogger

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        client = FakeRevenueCatClient()
        analyticsLogger = FakeAnalyticsLogger()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(publicApiKey: String = "test_key"): SubscriptionViewModel {
        val dispatcherProvider = FakeDispatcherProvider()
        val repository = RevenueCatEntitlementRepository(
            client = client,
            identityCoordinator = RevenueCatIdentityCoordinator(
                context = context,
                client = client,
                authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut),
                publicApiKey = publicApiKey,
                dispatcherProvider = dispatcherProvider,
            ),
            publicApiKey = publicApiKey,
            isDebugMenuEnabled = false,
            dispatcherProvider = dispatcherProvider,
        )
        return SubscriptionViewModel(repository, analyticsLogger, context)
    }

    @Test
    fun `logs paywall viewed on init`() = runTest {
        buildViewModel()
        assertThat(analyticsLogger.loggedEvents).contains(SubscriptionAnalyticsEvents.PAYWALL_VIEWED)
    }

    @Test
    fun `needs-subscription state lists both offered packages once offerings load`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value.screenState
        assertThat(state).isInstanceOf(PaywallScreenState.NeedsSubscription::class.java)
        val packages = (state as PaywallScreenState.NeedsSubscription).packages
        assertThat(packages).hasSize(2)
        assertThat(packages.map { it.productId }).containsExactly(
            "localbuzz_pro_monthly",
            "localbuzz_pro_yearly",
        )
    }

    @Test
    fun `offerings load failure surfaces OfferingsUnavailable and retry reloads`() = runTest {
        client.offeringsResult = RevenueCatOutcome.Failure(
            com.localbuzz.app.core.billing.revenuecat.RevenueCatClientError(
                com.localbuzz.app.core.billing.revenuecat.RevenueCatErrorCode.NETWORK_ERROR,
                "offline",
            ),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.screenState).isInstanceOf(PaywallScreenState.OfferingsUnavailable::class.java)

        client.offeringsResult = RevenueCatOutcome.Success(FakeRevenueCatClient.defaultOfferings())
        viewModel.onAction(SubscriptionUiAction.RetryClicked)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.screenState).isInstanceOf(PaywallScreenState.NeedsSubscription::class.java)
    }

    @Test
    fun `package selection is reflected in uiState and logged`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SubscriptionUiAction.PackageSelected("annual"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.selectedPackageId).isEqualTo("annual")
        assertThat(analyticsLogger.loggedEvents).contains(SubscriptionAnalyticsEvents.PACKAGE_SELECTED)
    }

    @Test
    fun `successful purchase triggers a navigate-back event only after CustomerInfo confirms it`() = runTest {
        client.purchaseResult = PurchaseOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(SubscriptionUiAction.PackageSelected("monthly"))

        var navigated = false
        val job = launch {
            viewModel.navigateBackOnConfirmedPurchase.first()
            navigated = true
        }
        viewModel.onAction(SubscriptionUiAction.SubscribeClicked(FakeActivity()))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(navigated).isTrue()
        assertThat(analyticsLogger.loggedEvents).contains(SubscriptionAnalyticsEvents.PURCHASE_COMPLETED)
        job.cancel()
    }

    @Test
    fun `cancelled purchase is not treated as a failure and does not navigate back`() = runTest {
        client.purchaseResult = PurchaseOutcome.Cancelled
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(SubscriptionUiAction.PackageSelected("monthly"))

        viewModel.onAction(SubscriptionUiAction.SubscribeClicked(FakeActivity()))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(analyticsLogger.loggedEvents).contains(SubscriptionAnalyticsEvents.PURCHASE_CANCELLED)
        assertThat(analyticsLogger.loggedEvents).doesNotContain(SubscriptionAnalyticsEvents.PURCHASE_COMPLETED)
        assertThat(viewModel.uiState.value.infoMessage).isNotNull()
    }

    @Test
    fun `restore does not run automatically on init`() = runTest {
        buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(analyticsLogger.loggedEvents).doesNotContain(SubscriptionAnalyticsEvents.RESTORE_STARTED)
    }

    @Test
    fun `restore action logs started and completed`() = runTest {
        client.restoreResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(SubscriptionUiAction.RestorePurchasesClicked)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(analyticsLogger.loggedEvents).contains(SubscriptionAnalyticsEvents.RESTORE_STARTED)
        assertThat(analyticsLogger.loggedEvents).contains(SubscriptionAnalyticsEvents.RESTORE_COMPLETED)
        assertThat(viewModel.uiState.value.infoMessage).isNotNull()
    }

    private class FakeActivity : Activity()
}
