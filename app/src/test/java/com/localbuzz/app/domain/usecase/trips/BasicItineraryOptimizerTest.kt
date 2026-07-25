package com.localbuzz.app.domain.usecase.trips

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.itinerary.testTrip
import com.localbuzz.app.core.itinerary.testTripItem
import com.localbuzz.app.domain.model.GeoLocation
import org.junit.Test
import java.time.LocalDate

class BasicItineraryOptimizerTest {

    private val optimizer = BasicItineraryOptimizer()

    @Test
    fun `fixed items are never proposed as changed`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val fixed = testTripItem("fixed", isFixed = true, sortOrder = 0, geo = GeoLocation(39.7, -104.9))
        val flexible = listOf(
            testTripItem("flex-far", isFixed = false, sortOrder = 1, geo = GeoLocation(41.0, -105.5)),
            testTripItem("flex-near", isFixed = false, sortOrder = 2, geo = GeoLocation(39.71, -104.91)),
        )
        val proposal = optimizer.generateProposal(trip, listOf(fixed) + flexible)

        assertThat(proposal.changes.map { it.itemId }).doesNotContain("fixed")
    }

    @Test
    fun `groups geographically close flexible items when every flexible item has coordinates`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val anchor = testTripItem("anchor", isFixed = true, sortOrder = 0, geo = GeoLocation(39.7392, -104.9903))
        // far is scheduled BEFORE near in the original order, despite near being much closer
        // to the anchor — a correct proximity-based reorder must swap them.
        val far = testTripItem("far", isFixed = false, sortOrder = 1, geo = GeoLocation(40.5, -105.5))
        val near = testTripItem("near", isFixed = false, sortOrder = 2, geo = GeoLocation(39.74, -104.99))
        val proposal = optimizer.generateProposal(trip, listOf(anchor, far, near))

        val nearChange = proposal.changes.single { it.itemId == "near" }
        val farChange = proposal.changes.single { it.itemId == "far" }
        assertThat(nearChange.proposedSortOrder).isLessThan(farChange.proposedSortOrder)
    }

    @Test
    fun `falls back to time-based sort and flags a warning when any flexible item lacks coordinates`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val items = listOf(
            testTripItem("has-geo", isFixed = false, sortOrder = 0, geo = GeoLocation(39.7, -104.9)),
            testTripItem("no-geo", isFixed = false, sortOrder = 1, geo = null),
        )
        val proposal = optimizer.generateProposal(trip, items)

        assertThat(proposal.warnings.any { it.type == TripOptimizationWarningType.LOW_CONFIDENCE }).isTrue()
    }

    @Test
    fun `never alters date, startTime, or endTime - only sortOrder`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val items = listOf(
            testTripItem("a", isFixed = false, sortOrder = 1, startTime = "18:00", geo = GeoLocation(39.7, -104.9)),
            testTripItem("b", isFixed = false, sortOrder = 0, startTime = "09:00", geo = GeoLocation(41.0, -105.5)),
        )
        val proposal = optimizer.generateProposal(trip, items)

        proposal.changes.forEach { change ->
            assertThat(change.proposedDate).isEqualTo(change.previousDate)
            assertThat(change.proposedStartTime).isEqualTo(change.previousStartTime)
        }
    }

    @Test
    fun `an already-optimal itinerary proposes no changes`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val items = listOf(testTripItem("only", isFixed = false, sortOrder = 0))
        val proposal = optimizer.generateProposal(trip, items)

        assertThat(proposal.isEmpty).isTrue()
    }

    @Test
    fun `existing conflicts are flagged as warnings, never silently resolved`() {
        val trip = testTrip(startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1))
        val items = listOf(
            testTripItem("a", startTime = "18:00", endTime = "20:00", isFixed = false),
            testTripItem("b", startTime = "19:00", endTime = "21:00", isFixed = false),
        )
        val proposal = optimizer.generateProposal(trip, items)

        assertThat(proposal.warnings.any { it.type == TripOptimizationWarningType.UNRESOLVED_CONFLICT }).isTrue()
        // The optimizer only ever proposes sortOrder changes — it never rewrites a time to "fix" the overlap.
        proposal.changes.forEach { assertThat(it.proposedStartTime).isEqualTo(it.previousStartTime) }
    }

    @Test
    fun `unscheduled items are flagged, not silently dropped`() {
        val trip = testTrip()
        val items = listOf(testTripItem("floating", date = null))
        val proposal = optimizer.generateProposal(trip, items)

        assertThat(proposal.warnings.any { it.type == TripOptimizationWarningType.ITEM_UNSCHEDULED }).isTrue()
    }

    @Test
    fun `is always labeled BASIC, never GEMINI`() {
        val trip = testTrip()
        val proposal = optimizer.generateProposal(trip, emptyList())
        assertThat(proposal.generatedBy).isEqualTo(OptimizationSource.BASIC)
    }
}
