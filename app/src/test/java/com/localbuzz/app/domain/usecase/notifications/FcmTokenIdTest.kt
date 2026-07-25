package com.localbuzz.app.domain.usecase.notifications

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FcmTokenIdTest {

    @Test
    fun `is deterministic for the same input`() {
        assertThat(deriveFcmTokenId("device-1")).isEqualTo(deriveFcmTokenId("device-1"))
    }

    @Test
    fun `differs for different input`() {
        assertThat(deriveFcmTokenId("device-1")).isNotEqualTo(deriveFcmTokenId("device-2"))
    }

    @Test
    fun `is a lowercase hex string at most 32 characters`() {
        val id = deriveFcmTokenId("some-random-uuid-1234")
        assertThat(id.length).isAtMost(32)
        assertThat(id).matches("[0-9a-f]+")
    }
}
