package com.localbuzz.app.domain.usecase.trips

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class TripValidationTest {

    private val start = LocalDate.of(2026, 8, 1)
    private val end = LocalDate.of(2026, 8, 5)

    @Test
    fun `a well-formed trip passes validation`() {
        val result = TripValidation.validate("Denver Weekend", "Denver, CO", start, end, listOf("food_drink"))
        assertThat(result.isValid).isTrue()
    }

    @Test
    fun `blank name is rejected`() {
        val result = TripValidation.validate("", "Denver, CO", start, end, emptyList())
        assertThat(result.errors).containsKey("name")
    }

    @Test
    fun `missing destination is rejected`() {
        val result = TripValidation.validate("Trip", null, start, end, emptyList())
        assertThat(result.errors).containsKey("destination")
    }

    @Test
    fun `end date before start date is rejected`() {
        val result = TripValidation.validate("Trip", "Denver", end, start, emptyList())
        assertThat(result.errors).containsKey("endDate")
    }

    @Test
    fun `end date equal to start date is allowed`() {
        val result = TripValidation.validate("Trip", "Denver", start, start, emptyList())
        assertThat(result.errors).doesNotContainKey("endDate")
    }

    @Test
    fun `an unreasonably long trip is rejected`() {
        val result = TripValidation.validate("Trip", "Denver", start, start.plusDays(90), emptyList())
        assertThat(result.errors).containsKey("endDate")
    }

    @Test
    fun `too many interests is rejected`() {
        val result = TripValidation.validate("Trip", "Denver", start, end, (1..25).map { "interest$it" })
        assertThat(result.errors).containsKey("interests")
    }

    @Test
    fun `missing start or end date is rejected`() {
        assertThat(TripValidation.validate("Trip", "Denver", null, end, emptyList()).errors).containsKey("startDate")
        assertThat(TripValidation.validate("Trip", "Denver", start, null, emptyList()).errors).containsKey("endDate")
    }
}
