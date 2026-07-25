package com.localbuzz.app.feature.details.format

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class BusinessOpenStatusFormatterTest {

    private fun clockAt(isoUtc: String): Clock = Clock.fixed(Instant.parse(isoUtc), ZoneId.of("UTC"))

    private val fridayHours = BusinessHours(
        timezone = "America/Denver",
        weekly = mapOf(
            "friday" to DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "20:00"))),
            "saturday" to DayHours(closed = false, intervals = listOf(OpeningInterval("10:00", "18:00"))),
        ),
    )

    @Test
    fun `missing hours reports Hours unavailable`() {
        assertThat(BusinessOpenStatusFormatter.statusText(null, clockAt("2026-07-24T20:00:00Z"))).isEqualTo("Hours unavailable")
    }

    @Test
    fun `open now reports the closing time`() {
        val clock = clockAt("2026-07-24T20:00:00Z") // Friday 14:00 MDT
        assertThat(BusinessOpenStatusFormatter.statusText(fridayHours, clock)).isEqualTo("Closes at 8:00 PM")
    }

    @Test
    fun `closed with a later opening today reports that time`() {
        val clock = clockAt("2026-07-24T13:00:00Z") // Friday 07:00 MDT, before opening
        assertThat(BusinessOpenStatusFormatter.statusText(fridayHours, clock)).isEqualTo("Opens at 9:00 AM")
    }

    @Test
    fun `closed after today's hours reports the next open day`() {
        val clock = clockAt("2026-07-25T03:00:00Z") // Friday 21:00 MDT, after closing
        assertThat(BusinessOpenStatusFormatter.statusText(fridayHours, clock)).isEqualTo("Opens Sat at 10:00 AM")
    }

    @Test
    fun `an explicitly closed day with no future open interval reports Closed`() {
        val hours = BusinessHours(timezone = "America/Denver", weekly = mapOf("friday" to DayHours(closed = true, intervals = emptyList())))
        assertThat(BusinessOpenStatusFormatter.statusText(hours, clockAt("2026-07-24T20:00:00Z"))).isEqualTo("Closed")
    }

    @Test
    fun `an overnight interval still reports the correct closing time`() {
        val overnight = BusinessHours(
            timezone = "America/Denver",
            weekly = mapOf("friday" to DayHours(closed = false, intervals = listOf(OpeningInterval("17:00", "02:00")))),
        )
        val clock = clockAt("2026-07-25T05:00:00Z") // Friday 23:00 MDT
        assertThat(BusinessOpenStatusFormatter.statusText(overnight, clock)).isEqualTo("Closes at 2:00 AM")
    }
}
