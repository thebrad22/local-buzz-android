package com.localbuzz.app.core.billing

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class NoOpEntitlementRepositoryTest {

    @Test
    fun `reports Pro inactive and billing not configured`() = runTest {
        val repository: EntitlementRepository = NoOpEntitlementRepository()
        val status = repository.entitlementStatus.first()

        assertThat(status.isProActive).isFalse()
        assertThat(status.configurationState).isEqualTo(BillingConfigurationState.NOT_CONFIGURED)
    }

    @Test
    fun `refresh does not throw without a backend`() = runTest {
        val repository: EntitlementRepository = NoOpEntitlementRepository()
        repository.refresh()
    }
}
