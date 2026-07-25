package com.localbuzz.app.domain.usecase.business

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import org.junit.Test

class BusinessHoursValidationTest {

    @Test
    fun `closed day with no intervals is valid`() {
        assertThat(BusinessHoursValidation.validateDay(DayHours(closed = true))).isEmpty()
    }

    @Test
    fun `open day with no intervals is invalid`() {
        assertThat(BusinessHoursValidation.validateDay(DayHours(closed = false, intervals = emptyList()))).isNotEmpty()
    }

    @Test
    fun `single interval is valid`() {
        val day = DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00")))
        assertThat(BusinessHoursValidation.validateDay(day)).isEmpty()
    }

    @Test
    fun `multiple non-overlapping intervals are valid`() {
        val day = DayHours(
            closed = false,
            intervals = listOf(OpeningInterval("09:00", "12:00"), OpeningInterval("13:00", "18:00")),
        )
        assertThat(BusinessHoursValidation.validateDay(day)).isEmpty()
    }

    @Test
    fun `overnight interval is valid on its own`() {
        val day = DayHours(closed = false, intervals = listOf(OpeningInterval("22:00", "02:00")))
        assertThat(BusinessHoursValidation.validateDay(day)).isEmpty()
    }

    @Test
    fun `overlapping intervals are invalid`() {
        val day = DayHours(
            closed = false,
            intervals = listOf(OpeningInterval("09:00", "14:00"), OpeningInterval("13:00", "18:00")),
        )
        assertThat(BusinessHoursValidation.validateDay(day)).isNotEmpty()
    }

    @Test
    fun `overnight interval overlapping a late interval is invalid`() {
        val day = DayHours(
            closed = false,
            intervals = listOf(OpeningInterval("20:00", "01:00"), OpeningInterval("23:00", "23:30")),
        )
        assertThat(BusinessHoursValidation.validateDay(day)).isNotEmpty()
    }

    @Test
    fun `malformed time format is invalid`() {
        val day = DayHours(closed = false, intervals = listOf(OpeningInterval("9am", "5pm")))
        assertThat(BusinessHoursValidation.validateDay(day)).isNotEmpty()
    }

    @Test
    fun `identical open and close time is invalid`() {
        val day = DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "09:00")))
        assertThat(BusinessHoursValidation.validateDay(day)).isNotEmpty()
    }

    @Test
    fun `full week validation reports only invalid days`() {
        val hours = BusinessHours(
            timezone = "America/Denver",
            weekly = mapOf(
                "monday" to DayHours(closed = true),
                "tuesday" to DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00"))),
                "wednesday" to DayHours(closed = false, intervals = emptyList()),
            ),
        )
        val errors = BusinessHoursValidation.validate(hours)
        assertThat(errors.keys).containsExactly("wednesday")
        assertThat(BusinessHoursValidation.isValid(hours)).isFalse()
    }

    @Test
    fun `copy to other days replicates the source day`() {
        val source = DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00")))
        val weekly = mapOf("monday" to source, "tuesday" to DayHours(closed = true))
        val result = BusinessHoursValidation.copyToOtherDays(weekly, "monday", listOf("tuesday"))
        assertThat(result["tuesday"]).isEqualTo(source)
    }

    @Test
    fun `empty week has every day closed`() {
        val week = BusinessHoursValidation.emptyWeek()
        assertThat(week).hasSize(7)
        assertThat(week.values.all { it.closed }).isTrue()
    }
}
