package com.localbuzz.app.feature.details.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SpecialExpirationFormatterTest {

    private val zone = ZoneId.of("America/Denver")

    @Test
    fun `already-passed expiration reports Expired`() {
        val now = Instant.parse("2026-07-24T20:00:00Z")
        val expiresAt = now.minusSeconds(60)
        assertThat(SpecialExpirationFormatter.format(expiresAt, now, zone)).isEqualTo("Expired")
    }

    @Test
    fun `expiring later the same local calendar day reports Ends today`() {
        val now = Instant.parse("2026-07-24T20:00:00Z") // Friday 14:00 MDT
        val expiresAt = Instant.parse("2026-07-25T02:00:00Z") // Friday 20:00 MDT
        assertThat(SpecialExpirationFormatter.format(expiresAt, now, zone)).isEqualTo("Ends today")
    }

    @Test
    fun `expiring the next local calendar day reports Ends tomorrow`() {
        val now = Instant.parse("2026-07-24T20:00:00Z") // Friday 14:00 MDT
        val expiresAt = Instant.parse("2026-07-25T20:00:00Z") // Saturday 14:00 MDT
        assertThat(SpecialExpirationFormatter.format(expiresAt, now, zone)).isEqualTo("Ends tomorrow")
    }

    @Test
    fun `expiring several days out reports N days remaining`() {
        val now = Instant.parse("2026-07-24T20:00:00Z")
        val expiresAt = Instant.parse("2026-07-27T20:00:00Z")
        assertThat(SpecialExpirationFormatter.format(expiresAt, now, zone)).isEqualTo("3 days remaining")
    }

    @Test
    fun `expiring exactly now reports Expired, not Ends today`() {
        val now = Instant.parse("2026-07-24T20:00:00Z")
        assertThat(SpecialExpirationFormatter.format(now, now, zone)).isEqualTo("Expired")
    }
}
