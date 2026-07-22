package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.Timestamp
import com.localbuzz.app.data.dto.EntitlementDto
import org.junit.Test

class EntitlementMapperTest {

    @Test
    fun `maps a well-formed DTO to domain, including per-product expiration dates`() {
        val now = Timestamp.now()
        val dto = EntitlementDto(
            uid = "uid-1",
            activeEntitlements = listOf("pro"),
            expirationDates = mapOf("pro_monthly" to now),
            willRenew = true,
        )

        val domain = dto.toDomain()

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.activeEntitlements).containsExactly("pro")
        assertThat(domain.willRenew).isTrue()
        assertThat(domain.expirationDates).containsKey("pro_monthly")
    }

    @Test
    fun `maps an empty entitlement doc without throwing`() {
        val domain = EntitlementDto(uid = "uid-1").toDomain()
        assertThat(domain.activeEntitlements).isEmpty()
        assertThat(domain.willRenew).isFalse()
    }
}
