package com.localbuzz.app.core.itinerary

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ItineraryCalendarIntentTest {

    @Test
    fun `no date means no calendar action is offered`() {
        val item = testTripItem("a", date = null)
        assertThat(ItineraryCalendarIntent.canAddToCalendar(item)).isFalse()
        assertThat(ItineraryCalendarIntent.buildFields(item, null)).isNull()
    }

    @Test
    fun `missing end time defaults to a 2-hour duration`() {
        val item = testTripItem("a", startTime = "18:00", endTime = null)
        val fields = ItineraryCalendarIntent.buildFields(item, "America/Denver")!!

        val durationMillis = fields.endInstant.toEpochMilli() - fields.startInstant.toEpochMilli()
        assertThat(durationMillis).isEqualTo(2 * 60 * 60 * 1000L)
    }

    @Test
    fun `missing start time defaults to 9am`() {
        val item = testTripItem("a", startTime = null)
        val fields = ItineraryCalendarIntent.buildFields(item, "UTC")!!

        val expected = Instant.parse("${item.date}T09:00:00Z")
        assertThat(fields.startInstant).isEqualTo(expected)
    }

    @Test
    fun `item timezone takes priority over the fallback trip timezone`() {
        val item = testTripItem("a", startTime = "12:00").copy(timezone = "America/New_York")
        val fields = ItineraryCalendarIntent.buildFields(item, "America/Los_Angeles")!!

        assertThat(fields.timezoneId).isEqualTo("America/New_York")
    }

    @Test
    fun `falls back to the trip timezone when the item has none`() {
        val item = testTripItem("a", startTime = "12:00")
        val fields = ItineraryCalendarIntent.buildFields(item, "America/Denver")!!

        assertThat(fields.timezoneId).isEqualTo("America/Denver")
    }

    @Test
    fun `location joins venue and address, and is null when both are absent`() {
        val withVenue = testTripItem("a", venueName = "Union Station")
        assertThat(ItineraryCalendarIntent.buildFields(withVenue, "UTC")!!.location).isEqualTo("Union Station")

        val bare = testTripItem("b", venueName = null)
        assertThat(ItineraryCalendarIntent.buildFields(bare, "UTC")!!.location).isNull()
    }

    @Test
    fun `title always matches the item title`() {
        val item = testTripItem("a", title = "Rooftop Dinner")
        assertThat(ItineraryCalendarIntent.buildFields(item, "UTC")!!.title).isEqualTo("Rooftop Dinner")
    }

    @Test
    fun `an unparseable stored timezone falls back to the system default rather than crashing`() {
        val item = testTripItem("a", startTime = "12:00").copy(timezone = "Not/A_Real_Zone")
        val fields = ItineraryCalendarIntent.buildFields(item, "UTC")

        assertThat(fields).isNotNull()
        assertThat(fields!!.timezoneId).isEqualTo(ZoneId.systemDefault().id)
    }
}
