package com.localbuzz.app.core.itinerary

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class TripShareTextBuilderTest {

    @Test
    fun `share text includes trip name, destination, and dates but no Firestore path`() {
        val trip = testTrip(id = "trip-secret-id-123")
        val text = TripShareTextBuilder.buildTripShareText(trip, DayGrouper.groupByDay(trip, emptyList()))

        assertThat(text).contains(trip.name)
        assertThat(text).contains(trip.destinationLabel!!)
        assertThat(text).doesNotContain("trip-secret-id-123")
        assertThat(text).doesNotContain("trips/")
    }

    @Test
    fun `each scheduled day lists its items with time and venue`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val items = listOf(testTripItem("a", startTime = "09:00", venueName = "Union Station", title = "Breakfast"))
        val days = DayGrouper.groupByDay(trip, items)

        val text = TripShareTextBuilder.buildTripShareText(trip, days)

        assertThat(text).contains("Breakfast")
        assertThat(text).contains("Union Station")
        assertThat(text).contains("09:00")
    }

    @Test
    fun `days with no items are omitted from the share text`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 3))
        val items = listOf(testTripItem("a", date = LocalDate.of(2026, 8, 1)))
        val days = DayGrouper.groupByDay(trip, items)
        assertThat(days).hasSize(3)

        val text = TripShareTextBuilder.buildTripShareText(trip, days)
        val dayFormat = java.time.format.DateTimeFormatter.ofPattern("EEEE, MMM d")

        assertThat(text).contains(LocalDate.of(2026, 8, 1).format(dayFormat))
        assertThat(text).doesNotContain(LocalDate.of(2026, 8, 2).format(dayFormat))
        assertThat(text).doesNotContain(LocalDate.of(2026, 8, 3).format(dayFormat))
    }

    @Test
    fun `item share text never includes a private Firestore path`() {
        val trip = testTrip()
        val item = testTripItem("item-secret-456", title = "Dinner")
        val text = TripShareTextBuilder.buildItemShareText(trip, item)

        assertThat(text).contains("Dinner")
        assertThat(text).doesNotContain("item-secret-456")
    }
}
