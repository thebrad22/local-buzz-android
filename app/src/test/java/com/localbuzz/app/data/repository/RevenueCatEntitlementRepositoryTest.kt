package com.localbuzz.app.data.repository

import android.app.Activity
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.billing.revenuecat.FakeAuthStateAuthRepository
import com.localbuzz.app.core.billing.revenuecat.FakeRevenueCatClient
import com.localbuzz.app.core.billing.revenuecat.PurchaseOutcome
import com.localbuzz.app.core.billing.revenuecat.RevenueCatClientError
import com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementState
import com.localbuzz.app.core.billing.revenuecat.RevenueCatErrorCode
import com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator
import com.localbuzz.app.core.billing.revenuecat.RevenueCatOutcome
import com.localbuzz.app.core.billing.revenuecat.isProUnlocked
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
class RevenueCatEntitlementRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun repository(
        client: FakeRevenueCatClient = FakeRevenueCatClient(),
        publicApiKey: String = "test_public_key",
        isDebugMenuEnabled: Boolean = true,
    ): RevenueCatEntitlementRepository {
        val dispatcherProvider = FakeDispatcherProvider()
        val coordinator = RevenueCatIdentityCoordinator(
            context = context,
            client = client,
            authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut),
            publicApiKey = publicApiKey,
            dispatcherProvider = dispatcherProvider,
        )
        return RevenueCatEntitlementRepository(
            client = client,
            identityCoordinator = coordinator,
            publicApiKey = publicApiKey,
            isDebugMenuEnabled = isDebugMenuEnabled,
            dispatcherProvider = dispatcherProvider,
        )
    }

    @Test
    fun `reports NotConfigured when no public key is set`() = runTest {
        val sut = repository(publicApiKey = "")
        assertThat(sut.state.value).isEqualTo(RevenueCatEntitlementState.NotConfigured)
    }

    @Test
    fun `resolves to Free when the customer has no pro entitlement`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        }
        val sut = repository(client)
        sut.refresh()
        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Free::class.java)
        assertThat(sut.state.value.isProUnlocked).isFalse()
    }

    @Test
    fun `resolves to Pro when the customer has an active healthy pro entitlement`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
        }
        val sut = repository(client)
        sut.refresh()
        val state = sut.state.value
        assertThat(state).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)
        assertThat(state.isProUnlocked).isTrue()
    }

    @Test
    fun `resolves to BillingIssue when active but flagged with a billing problem, and access is not revoked`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo(billingIssue = true))
        }
        val sut = repository(client)
        sut.refresh()
        val state = sut.state.value
        assertThat(state).isInstanceOf(RevenueCatEntitlementState.BillingIssue::class.java)
        assertThat(state.isProUnlocked).isTrue()
    }

    @Test
    fun `resolves to Expired when the entitlement lapsed`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.expiredCustomerInfo())
        }
        val sut = repository(client)
        sut.refresh()
        val state = sut.state.value
        assertThat(state).isInstanceOf(RevenueCatEntitlementState.Expired::class.java)
        assertThat(state.isProUnlocked).isFalse()
    }

    @Test
    fun `a transient refresh failure does not clobber a previously known-good state`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
        }
        val sut = repository(client)
        sut.refresh()
        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)

        client.customerInfoResult = RevenueCatOutcome.Failure(RevenueCatClientError(RevenueCatErrorCode.NETWORK_ERROR, "offline"))
        sut.refresh()

        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)
    }

    @Test
    fun `updated CustomerInfo pushed by the SDK listener updates state without an explicit refresh`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        }
        val sut = repository(client)
        sut.refresh()
        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Free::class.java)

        client.emitCustomerInfoUpdate(FakeRevenueCatClient.proCustomerInfo())

        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)
    }

    @Test
    fun `maps rich state down to the legacy thin EntitlementStatus for existing callers`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
        }
        val sut = repository(client)
        sut.refresh()

        val legacyStatus = sut.entitlementStatus.first()

        assertThat(legacyStatus.isProActive).isTrue()
        assertThat(legacyStatus.configurationState)
            .isEqualTo(com.localbuzz.app.core.billing.BillingConfigurationState.CONFIGURED)
    }

    @Test
    fun `purchase success unlocks Pro from a verified CustomerInfo`() = runTest {
        val purchased = FakeRevenueCatClient.proCustomerInfo()
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
            purchaseResult = PurchaseOutcome.Success(purchased)
        }
        val sut = repository(client)
        sut.refresh()

        val outcome = sut.purchase(FakeActivity(), FakeRevenueCatClient.defaultOfferings().offerings.values.first().packages.first())

        assertThat(outcome).isInstanceOf(PurchaseOutcome.Success::class.java)
        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)
    }

    @Test
    fun `purchase cancellation is not treated as an error and does not unlock Pro`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
            purchaseResult = PurchaseOutcome.Cancelled
        }
        val sut = repository(client)
        sut.refresh()

        val outcome = sut.purchase(FakeActivity(), FakeRevenueCatClient.defaultOfferings().offerings.values.first().packages.first())

        assertThat(outcome).isEqualTo(PurchaseOutcome.Cancelled)
        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Free::class.java)
    }

    @Test
    fun `already-owned purchase result re-fetches CustomerInfo rather than trusting the callback alone`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
            purchaseResult = PurchaseOutcome.Failed(RevenueCatClientError(RevenueCatErrorCode.PRODUCT_ALREADY_OWNED, "already owned"))
        }
        val sut = repository(client)
        sut.refresh()

        val outcome = sut.purchase(FakeActivity(), FakeRevenueCatClient.defaultOfferings().offerings.values.first().packages.first())

        assertThat(outcome).isInstanceOf(PurchaseOutcome.AlreadyOwned::class.java)
        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)
    }

    @Test
    fun `restore with an active pro entitlement reports success`() = runTest {
        val client = FakeRevenueCatClient().apply {
            restoreResult = RevenueCatOutcome.Success(FakeRevenueCatClient.proCustomerInfo())
        }
        val sut = repository(client)

        val outcome = sut.restore()

        assertThat(outcome).isInstanceOf(RestoreOutcome.Success::class.java)
    }

    @Test
    fun `restore with no active entitlements reports NoPurchasesFound`() = runTest {
        val client = FakeRevenueCatClient().apply {
            restoreResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        }
        val sut = repository(client)

        val outcome = sut.restore()

        assertThat(outcome).isEqualTo(RestoreOutcome.NoPurchasesFound)
    }

    @Test
    fun `restore network failure surfaces as Failed`() = runTest {
        val client = FakeRevenueCatClient().apply {
            restoreResult = RevenueCatOutcome.Failure(RevenueCatClientError(RevenueCatErrorCode.NETWORK_ERROR, "offline"))
        }
        val sut = repository(client)

        val outcome = sut.restore()

        assertThat(outcome).isInstanceOf(RestoreOutcome.Failed::class.java)
    }

    @Test
    fun `debug override replaces the real state when the debug menu flag is on`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        }
        val sut = repository(client, isDebugMenuEnabled = true)
        sut.refresh()

        sut.setDebugOverride(RevenueCatEntitlementState.Pro(com.localbuzz.app.core.billing.revenuecat.EntitlementDetail()))

        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Pro::class.java)
    }

    @Test
    fun `debug override is excluded when the debug menu flag is off (never affects a release build)`() = runTest {
        val client = FakeRevenueCatClient().apply {
            customerInfoResult = RevenueCatOutcome.Success(FakeRevenueCatClient.freeCustomerInfo())
        }
        val sut = repository(client, isDebugMenuEnabled = false)
        sut.refresh()

        sut.setDebugOverride(RevenueCatEntitlementState.Pro(com.localbuzz.app.core.billing.revenuecat.EntitlementDetail()))

        assertThat(sut.state.value).isInstanceOf(RevenueCatEntitlementState.Free::class.java)
    }

    private class FakeActivity : Activity()
}
