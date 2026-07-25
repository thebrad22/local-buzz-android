package com.localbuzz.app.core.analytics

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SensitiveParamGuardTest {

    @Test
    fun `flags obviously sensitive keys`() {
        listOf("email", "userEmail", "phone", "address", "dob", "gender", "fullName", "lat", "lng", "authToken", "couponCode", "paymentMethod", "password").forEach { key ->
            assertThat(isSensitiveParamKey(key)).isTrue()
        }
    }

    @Test
    fun `does not flag the allowlisted safe params`() {
        listOf("entityType", "category", "distanceBucket", "sponsored", "isPro", "resultCount", "screen", "method", "outcome").forEach { key ->
            assertThat(isSensitiveParamKey(key)).isFalse()
        }
    }
}
