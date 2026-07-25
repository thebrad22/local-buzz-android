package com.localbuzz.app.core.itinerary

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.GeoLocation
import org.junit.Test
import java.time.LocalDate

class ConflictDetectorTest {

    @Test
    fun `flags two flexible items with overlapping times as a warning, not blocking`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("a", startTime = "18:00", endTime = "20:00", isFixed = false),
            testTripItem("b", startTime = "19:00", endTime = "21:00", isFixed = false),
        )
        val conflicts = ConflictDetector.detectConflicts(trip, items)

        val overlap = conflicts.single { it.type == TripConflictType.TIME_OVERLAP }
        assertThat(overlap.severity).isEqualTo(TripConflictSeverity.WARNING)
        assertThat(overlap.itemIds).containsExactly("a", "b")
    }

    @Test
    fun `flags two fixed items with overlapping times as impossible same-time (blocking)`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("a", startTime = "18:00", endTime = "20:00", isFixed = true),
            testTripItem("b", startTime = "19:00", endTime = "21:00", isFixed = true),
        )
        val conflicts = ConflictDetector.detectConflicts(trip, items)

        val conflict = conflicts.single { it.type == TripConflictType.IMPOSSIBLE_SAME_TIME }
        assertThat(conflict.severity).isEqualTo(TripConflictSeverity.BLOCKING)
    }

    @Test
    fun `back-to-back items with no gap do not overlap`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("a", startTime = "18:00", endTime = "19:00"),
            testTripItem("b", startTime = "19:00", endTime = "20:00"),
        )
        assertThat(ConflictDetector.detectConflicts(trip, items).any { it.type == TripConflictType.TIME_OVERLAP }).isFalse()
    }

    @Test
    fun `end time before start time is a blocking conflict`() {
        val trip = testTrip()
        val items = listOf(testTripItem("a", startTime = "20:00", endTime = "18:00"))
        val conflicts = ConflictDetector.detectConflicts(trip, items)

        val conflict = conflicts.single { it.type == TripConflictType.END_BEFORE_START }
        assertThat(conflict.severity).isEqualTo(TripConflictSeverity.BLOCKING)
    }

    @Test
    fun `an item dated outside the trip's range is flagged`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 3))
        val items = listOf(testTripItem("a", date = LocalDate.of(2026, 8, 10), startTime = "09:00"))
        val conflicts = ConflictDetector.detectConflicts(trip, items)

        assertThat(conflicts.single().type).isEqualTo(TripConflictType.OUTSIDE_TRIP_DATES)
    }

    @Test
    fun `an item with a date but no start time is an info-level missing-time conflict`() {
        val trip = testTrip()
        val items = listOf(testTripItem("a", date = LocalDate.of(2026, 8, 1), startTime = null))
        val conflicts = ConflictDetector.detectConflicts(trip, items)

        val conflict = conflicts.single { it.type == TripConflictType.MISSING_TIME }
        assertThat(conflict.severity).isEqualTo(TripConflictSeverity.INFO)
    }

    @Test
    fun `the same event added twice is flagged as a duplicate`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("a", eventId = "event-1", date = LocalDate.of(2026, 8, 1)),
            testTripItem("b", eventId = "event-1", date = LocalDate.of(2026, 8, 2)),
        )
        val conflicts = ConflictDetector.detectConflicts(trip, items)

        val duplicate = conflicts.single { it.type == TripConflictType.DUPLICATE_EVENT }
        assertThat(duplicate.itemIds).containsExactly("a", "b")
    }

    @Test
    fun `different events are never flagged as duplicates`() {
        val trip = testTrip()
        val items = listOf(testTripItem("a", eventId = "event-1"), testTripItem("b", eventId = "event-2"))
        assertThat(ConflictDetector.detectConflicts(trip, items).any { it.type == TripConflictType.DUPLICATE_EVENT }).isFalse()
    }

    @Test
    fun `overlap detection is scoped per day - same times on different days never conflict`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("a", date = LocalDate.of(2026, 8, 1), startTime = "18:00", endTime = "20:00"),
            testTripItem("b", date = LocalDate.of(2026, 8, 2), startTime = "18:00", endTime = "20:00"),
        )
        assertThat(ConflictDetector.detectConflicts(trip, items).any { it.type == TripConflictType.TIME_OVERLAP }).isFalse()
    }

    @Test
    fun `a clean itinerary has no conflicts`() {
        val trip = testTrip()
        val items = listOf(
            testTripItem("a", date = LocalDate.of(2026, 8, 1), startTime = "09:00", endTime = "10:00", geo = GeoLocation(39.7, -104.9)),
            testTripItem("b", date = LocalDate.of(2026, 8, 1), startTime = "11:00", endTime = "12:00", geo = GeoLocation(39.8, -105.0)),
        )
        assertThat(ConflictDetector.detectConflicts(trip, items)).isEmpty()
    }
}
