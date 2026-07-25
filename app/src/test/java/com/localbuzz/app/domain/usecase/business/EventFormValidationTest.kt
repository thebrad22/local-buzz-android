package com.localbuzz.app.domain.usecase.business

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import org.junit.Test
import java.time.Instant

class EventFormValidationTest {

    private val start: Instant = Instant.parse("2026-08-01T18:00:00Z")

    @Test
    fun `blank title is invalid`() {
        assertThat(EventFormValidation.validateTitle("")).isNotNull()
    }

    @Test
    fun `end before start is invalid`() {
        assertThat(EventFormValidation.validateDates(start, start.minusSeconds(60))).isNotNull()
    }

    @Test
    fun `end after start is valid`() {
        assertThat(EventFormValidation.validateDates(start, start.plusSeconds(3600))).isNull()
    }

    @Test
    fun `null end is valid (open-ended event)`() {
        assertThat(EventFormValidation.validateDates(start, null)).isNull()
    }

    @Test
    fun `ticket url without scheme is invalid`() {
        assertThat(EventFormValidation.validateTicketUrl("tickets.example.com")).isNotNull()
    }

    @Test
    fun `negative capacity is invalid`() {
        assertThat(EventFormValidation.validateCapacity(-5)).isNotNull()
    }

    @Test
    fun `null capacity is valid (unlimited)`() {
        assertThat(EventFormValidation.validateCapacity(null)).isNull()
    }

    @Test
    fun `free cost never needs an amount`() {
        assertThat(EventFormValidation.validateCost(Cost(CostType.FREE))).isNull()
    }

    @Test
    fun `fixed cost without an amount is invalid`() {
        assertThat(EventFormValidation.validateCost(Cost(CostType.FIXED, minAmount = null))).isNotNull()
    }

    @Test
    fun `range cost with min greater than max is invalid`() {
        assertThat(EventFormValidation.validateCost(Cost(CostType.RANGE, minAmount = 50.0, maxAmount = 10.0))).isNotNull()
    }

    @Test
    fun `range cost with valid bounds passes`() {
        assertThat(EventFormValidation.validateCost(Cost(CostType.RANGE, minAmount = 10.0, maxAmount = 50.0))).isNull()
    }

    @Test
    fun `full valid form has no errors`() {
        val errors = EventFormValidation.validate(
            title = "Farmers Market", description = "Weekly market.", startAt = start, endAt = start.plusSeconds(7200),
            cost = Cost(CostType.FREE), ticketUrl = null, capacity = 100,
        )
        assertThat(errors).isEmpty()
    }
}
