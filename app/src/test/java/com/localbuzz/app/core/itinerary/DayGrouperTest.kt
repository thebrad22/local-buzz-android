package com.localbuzz.app.core.itinerary

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class DayGrouperTest {

    @Test
    fun `produces one bucket per trip day even when a day has no items`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 3))
        val days = DayGrouper.groupByDay(trip, emptyList())

        assertThat(days).hasSize(3)
        assertThat(days.map { it.date }).containsExactly(
            LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 2), LocalDate.of(2026, 8, 3),
        ).inOrder()
        assertThat(days.all { it.items.isEmpty() }).isTrue()
    }

    @Test
    fun `orders items within a day by start time, missing times last`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("c", startTime = null, sortOrder = 0),
            testTripItem("a", startTime = "09:00", sortOrder = 5),
            testTripItem("b", startTime = "14:00", sortOrder = 1),
        )
        val day = DayGrouper.groupByDay(trip, items).first()

        assertThat(day.items.map { it.id }).containsExactly("a", "b", "c").inOrder()
    }

    @Test
    fun `ties on start time fall back to sortOrder`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("second", startTime = null, sortOrder = 2),
            testTripItem("first", startTime = null, sortOrder = 1),
        )
        val day = DayGrouper.groupByDay(trip, items).first()

        assertThat(day.items.map { it.id }).containsExactly("first", "second").inOrder()
    }

    @Test
    fun `items with no date go to the unscheduled bucket, not any day`() {
        val trip = testTrip()
        val items = listOf(testTripItem("scheduled", date = LocalDate.of(2026, 8, 1)), testTripItem("floating", date = null))

        val days = DayGrouper.groupByDay(trip, items)
        val unscheduled = DayGrouper.unscheduledItems(items)

        assertThat(days.flatMap { it.items }.map { it.id }).containsExactly("scheduled")
        assertThat(unscheduled.map { it.id }).containsExactly("floating")
    }
}
