package com.localbuzz.app.domain.usecase.trips

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.GeoLocation
import org.junit.Test
import java.time.LocalDate

class TripItemValidationTest {

    private val tripStart = LocalDate.of(2026, 8, 1)
    private val tripEnd = LocalDate.of(2026, 8, 5)

    @Test
    fun `a well-formed item passes validation`() {
        val result = TripItemValidation.validate(
            "Dinner", LocalDate.of(2026, 8, 2), "18:00", "20:00", tripStart, tripEnd, "Reservation under Smith", GeoLocation(39.7, -104.9), null,
        )
        assertThat(result.isValid).isTrue()
    }

    @Test
    fun `blank title is rejected`() {
        val result = TripItemValidation.validate("", null, null, null, tripStart, tripEnd, null, null, null)
        assertThat(result.errors).containsKey("title")
    }

    @Test
    fun `date outside the trip range is rejected`() {
        val result = TripItemValidation.validate("Dinner", LocalDate.of(2026, 9, 1), null, null, tripStart, tripEnd, null, null, null)
        assertThat(result.errors).containsKey("date")
    }

    @Test
    fun `end time not after start time is rejected`() {
        val result = TripItemValidation.validate("Dinner", null, "20:00", "18:00", tripStart, tripEnd, null, null, null)
        assertThat(result.errors).containsKey("endTime")
    }

    @Test
    fun `unparseable time strings are rejected`() {
        val result = TripItemValidation.validate("Dinner", null, "not-a-time", null, tripStart, tripEnd, null, null, null)
        assertThat(result.errors).containsKey("startTime")
    }

    @Test
    fun `a boundary-valid coordinate never trips the redundant coordinate check`() {
        // GeoLocation's own init block already rejects an out-of-range lat/lng at construction
        // time, so a GeoLocation instance reaching this validator is always in-range by
        // construction — this just confirms the validator's own belt-and-suspenders check
        // doesn't false-positive on a legitimate boundary value (the poles / antimeridian).
        val result = TripItemValidation.validate("Dinner", null, null, null, tripStart, tripEnd, null, GeoLocation(90.0, 180.0), null)
        assertThat(result.errors).doesNotContainKey("coordinates")
    }

    @Test
    fun `an invalid coordinate is rejected by GeoLocation itself before the validator ever runs`() {
        assertThat(runCatching { GeoLocation(999.0, 0.0) }.isFailure).isTrue()
    }

    @Test
    fun `an unsafe source URL is rejected`() {
        val result = TripItemValidation.validate("Dinner", null, null, null, tripStart, tripEnd, null, null, "javascript:alert(1)")
        assertThat(result.errors).containsKey("sourceUrl")
    }

    @Test
    fun `a safe https source URL is accepted`() {
        val result = TripItemValidation.validate("Dinner", null, null, null, tripStart, tripEnd, null, null, "https://example.com/event")
        assertThat(result.errors).doesNotContainKey("sourceUrl")
    }

    @Test
    fun `overlong notes are rejected`() {
        val result = TripItemValidation.validate("Dinner", null, null, null, tripStart, tripEnd, "x".repeat(1001), null, null)
        assertThat(result.errors).containsKey("notes")
    }
}
