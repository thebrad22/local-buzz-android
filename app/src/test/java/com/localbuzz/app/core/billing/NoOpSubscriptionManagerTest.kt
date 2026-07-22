package com.localbuzz.app.core.billing

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class NoOpSubscriptionManagerTest {

    @Test
    fun `billing is never reported configured without a real RevenueCat key`() {
        val manager: SubscriptionManager = NoOpSubscriptionManager()
        assertThat(manager.isBillingConfigured).isFalse()
    }

    @Test
    fun `every purchase action reports not configured instead of fabricating success`() = runTest {
        val manager: SubscriptionManager = NoOpSubscriptionManager()

        assertThat(manager.purchaseMonthly()).isEqualTo(BillingActionResult.NotConfigured)
        assertThat(manager.purchaseAnnual()).isEqualTo(BillingActionResult.NotConfigured)
        assertThat(manager.restorePurchases()).isEqualTo(BillingActionResult.NotConfigured)
    }
}
