package com.localbuzz.app.core.itinerary

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.GeoLocation
import org.junit.Test

class ItineraryDistanceCalculatorTest {

    @Test
    fun `computes a segment between every consecutive pair, not every combination`() {
        val items = listOf(
            testTripItem("a", geo = GeoLocation(39.7392, -104.9903)),
            testTripItem("b", geo = GeoLocation(39.7500, -104.9950)),
            testTripItem("c", geo = GeoLocation(39.7600, -105.0000)),
        )
        val segments = ItineraryDistanceCalculator.computeDaySegments(items)

        assertThat(segments).hasSize(2)
        assertThat(segments[0].fromItemId).isEqualTo("a")
        assertThat(segments[0].toItemId).isEqualTo("b")
        assertThat(segments[1].fromItemId).isEqualTo("b")
        assertThat(segments[1].toItemId).isEqualTo("c")
    }

    @Test
    fun `distance is null, never guessed, when either endpoint lacks coordinates`() {
        val items = listOf(testTripItem("a", geo = GeoLocation(39.7392, -104.9903)), testTripItem("b", geo = null))
        val segments = ItineraryDistanceCalculator.computeDaySegments(items)

        assertThat(segments.single().distanceMiles).isNull()
    }

    @Test
    fun `distance between two known coordinates is a positive, plausible value`() {
        // Denver to Boulder, CO — roughly 25 miles apart.
        val items = listOf(
            testTripItem("denver", geo = GeoLocation(39.7392, -104.9903)),
            testTripItem("boulder", geo = GeoLocation(40.0150, -105.2705)),
        )
        val distance = ItineraryDistanceCalculator.computeDaySegments(items).single().distanceMiles!!

        assertThat(distance).isGreaterThan(20.0)
        assertThat(distance).isLessThan(30.0)
    }

    @Test
    fun `a single item produces no segments`() {
        assertThat(ItineraryDistanceCalculator.computeDaySegments(listOf(testTripItem("a")))).isEmpty()
    }
}
