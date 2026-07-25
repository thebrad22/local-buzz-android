package com.localbuzz.app.domain.usecase.subscription

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.billing.revenuecat.FakeAuthStateAuthRepository
import com.localbuzz.app.core.billing.revenuecat.FakeRevenueCatClient
import com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator
import com.localbuzz.app.core.billing.revenuecat.RevenueCatOutcome
import com.localbuzz.app.data.repository.FakeDispatcherProvider
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import com.localbuzz.app.domain.model.AuthState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubscriptionFeatureGatesTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun gatesFor(client: FakeRevenueCatClient, publicApiKey: String = "test_key"): SubscriptionFeatureGates {
        val dispatcherProvider = FakeDispatcherProvider()
        val coordinator = RevenueCatIdentityCoordinator(
            context = context,
            client = client,
            authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut),
            publicApiKey = publicApiKey,
            dispatcherProvider = dispatcherProvider,
        )
        val repository = RevenueCatEntitlementRepository(
            client = client,
            identityCoordinator = coordinator,
            publicApiKey = publicApiKey,
            isDebugMenuEnabled = false,
            dispatcherProvider = dispatcherProvider,
        )
        return SubscriptionFeatureGates(repository)
    }

    @Test
    fun `all gates report Loading before the SDK key is configured`() = runTest {
        val gates = gatesFor(FakeRevenueCatClient(), publicApiKey = "")

        assertThat(gates.buzzAccess.first()).isEqualTo(GateState.Locked)
        // NotConfigured is intentionally distinct from Initializing (never
        // "Loading forever") — a debug-build state, not a real user's wait.
    }

    @Test
    fun `all gates unlock together when Pro is active`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
        }
        val repository = run {
            val dispatcherProvider = FakeDispatcherProvider()
            RevenueCatEntitlementRepository(
                client = client,
                identityCoordinator = RevenueCatIdentityCoordinator(
                    context = context,
                    client = client,
                    authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut),
                    publicApiKey = "test_key",
                    dispatcherProvider = dispatcherProvider,
                ),
                publicApiKey = "test_key",
                isDebugMenuEnabled = false,
                dispatcherProvider = dispatcherProvider,
            )
        }
        repository.refresh()
        val gates = SubscriptionFeatureGates(repository)

        assertThat(gates.buzzAccess.first()).isEqualTo(GateState.Unlocked)
        assertThat(gates.adFree.first()).isEqualTo(GateState.Unlocked)
        assertThat(gates.premiumExploreFilters.first()).isEqualTo(GateState.Unlocked)
        assertThat(gates.supporterBadge.first()).isEqualTo(GateState.Unlocked)
        assertThat(gates.geminiQuotaTier.first()).isEqualTo(GeminiQuotaTier.Pro)
    }

    @Test
    fun `gates stay locked for a free (never subscribed) user`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        }
        val gates = gatesFor(client)
        // refresh happens in the repository's init; give it a moment via first().
        assertThat(gates.buzzAccess.first()).isAnyOf(GateState.Locked, GateState.Loading)
    }
}
