package com.localbuzz.app.feature.home.format

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SpecialHoursOverride
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class BusinessHoursCalculatorTest {

    // 2026-07-24 is a Friday; America/Denver is UTC-6 (MDT) on this date.
    private fun clockAtDenverLocal(isoUtc: String): Clock = Clock.fixed(Instant.parse(isoUtc), ZoneId.of("UTC"))

    private val standardFridayHours = BusinessHours(
        timezone = "America/Denver",
        weekly = mapOf(
            "friday" to DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00"))),
            "saturday" to DayHours(closed = true, intervals = emptyList()),
        ),
    )

    @Test
    fun `open during a weekly interval`() {
        val clock = clockAtDenverLocal("2026-07-24T20:00:00Z") // Friday 14:00 MDT
        assertThat(BusinessHoursCalculator.currentState(standardFridayHours, clock)).isEqualTo(BusinessOpenState.OPEN)
    }

    @Test
    fun `closed outside a weekly interval on the same day`() {
        val clock = clockAtDenverLocal("2026-07-25T02:00:00Z") // Friday 20:00 MDT
        assertThat(BusinessHoursCalculator.currentState(standardFridayHours, clock)).isEqualTo(BusinessOpenState.CLOSED)
    }

    @Test
    fun `explicitly closed day reports closed even with no intervals`() {
        val clock = clockAtDenverLocal("2026-07-25T20:00:00Z") // Saturday 14:00 MDT
        assertThat(BusinessHoursCalculator.currentState(standardFridayHours, clock)).isEqualTo(BusinessOpenState.CLOSED)
    }

    @Test
    fun `missing hours reports unavailable rather than assuming closed`() {
        val clock = clockAtDenverLocal("2026-07-24T20:00:00Z")
        assertThat(BusinessHoursCalculator.currentState(null, clock)).isEqualTo(BusinessOpenState.HOURS_UNAVAILABLE)
    }

    @Test
    fun `no entry for the current day of week reports unavailable`() {
        val hoursMissingSunday = BusinessHours(timezone = "America/Denver", weekly = mapOf("friday" to DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00")))))
        val sundayClock = clockAtDenverLocal("2026-07-26T20:00:00Z") // Sunday 14:00 MDT
        assertThat(BusinessHoursCalculator.currentState(hoursMissingSunday, sundayClock)).isEqualTo(BusinessOpenState.HOURS_UNAVAILABLE)
    }

    @Test
    fun `an invalid timezone reports unavailable`() {
        val invalid = BusinessHours(timezone = "Not/AZone", weekly = emptyMap())
        assertThat(BusinessHoursCalculator.currentState(invalid, clockAtDenverLocal("2026-07-24T20:00:00Z")))
            .isEqualTo(BusinessOpenState.HOURS_UNAVAILABLE)
    }

    @Test
    fun `a day marked open with no intervals and no closed flag reports unavailable`() {
        val incomplete = BusinessHours(
            timezone = "America/Denver",
            weekly = mapOf("friday" to DayHours(closed = false, intervals = emptyList())),
        )
        assertThat(BusinessHoursCalculator.currentState(incomplete, clockAtDenverLocal("2026-07-24T20:00:00Z")))
            .isEqualTo(BusinessOpenState.HOURS_UNAVAILABLE)
    }

    @Test
    fun `an overnight interval is open before local midnight`() {
        val overnight = BusinessHours(
            timezone = "America/Denver",
            weekly = mapOf("friday" to DayHours(closed = false, intervals = listOf(OpeningInterval("22:00", "02:00")))),
        )
        val clock = clockAtDenverLocal("2026-07-25T05:00:00Z") // Friday 23:00 MDT
        assertThat(BusinessHoursCalculator.currentState(overnight, clock)).isEqualTo(BusinessOpenState.OPEN)
    }

    @Test
    fun `a special-hours override for today wins over the weekly schedule`() {
        val withOverride = standardFridayHours.copy(
            specialHours = listOf(SpecialHoursOverride(date = "2026-07-24", closed = true)),
        )
        val clock = clockAtDenverLocal("2026-07-24T20:00:00Z") // would be OPEN per weekly hours
        assertThat(BusinessHoursCalculator.currentState(withOverride, clock)).isEqualTo(BusinessOpenState.CLOSED)
    }
}
