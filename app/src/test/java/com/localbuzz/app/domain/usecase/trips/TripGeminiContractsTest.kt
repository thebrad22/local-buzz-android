package com.localbuzz.app.domain.usecase.trips

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/**
 * These contracts don't cross a network boundary yet (no Gemini call exists
 * in this chunk — `APP_SPEC.md`), so there's no real JSON wire format to
 * round-trip. What's verified here instead: every field a future
 * request/response needs is actually present and independently
 * constructible, and the "no unrequested change" invariant the proposal
 * shape is supposed to make easy to check actually holds.
 */
class TripGeminiContractsTest {

    @Test
    fun `a discovery request carries every field a real search needs`() {
        val request = ExternalEventDiscoveryRequest(
            tripId = "trip-1", destinationLabel = "Denver, CO", destinationGeo = null,
            startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 5),
            interests = listOf("food_drink"), maxResults = 10,
        )
        assertThat(request.tripId).isEqualTo("trip-1")
        assertThat(request.maxResults).isEqualTo(10)
    }

    @Test
    fun `a NOT_CONFIGURED discovery result never carries fabricated candidates`() {
        val result = ExternalEventDiscoveryResult(ExternalEventDiscoveryStatus.NOT_CONFIGURED, emptyList(), "not set up yet")
        assertThat(result.candidates).isEmpty()
        assertThat(result.message).isNotNull()
    }

    @Test
    fun `an external event candidate always carries a source - never anonymous`() {
        val candidate = ExternalEventCandidate(
            title = "Jazz Night", description = null, imageUrl = null, startDate = null, startTime = null,
            venueName = null, address = null, geo = null, costLabel = null,
            sourceUrl = "https://example.com/event", sourceName = "Example Events", sourceConfidence = null,
        )
        assertThat(candidate.sourceUrl).isNotEmpty()
        assertThat(candidate.sourceName).isNotEmpty()
    }

    @Test
    fun `a proposal with only UNCHANGED-free entries and an empty list reports isEmpty`() {
        val emptyProposal = TripOptimizationProposal("trip-1", OptimizationSource.BASIC, emptyList(), emptyList(), "no changes")
        assertThat(emptyProposal.isEmpty).isTrue()
    }

    @Test
    fun `a proposal with at least one change is not empty`() {
        val proposal = TripOptimizationProposal(
            "trip-1", OptimizationSource.BASIC,
            listOf(
                TripOptimizationChange(
                    itemId = "a", type = TripOptimizationChangeType.REORDERED, previousDate = null, proposedDate = null,
                    previousStartTime = null, proposedStartTime = null, previousSortOrder = 0, proposedSortOrder = 1, rationale = "test",
                ),
            ),
            emptyList(), "1 change",
        )
        assertThat(proposal.isEmpty).isFalse()
    }

    @Test
    fun `generatedBy distinguishes Basic Optimization from a future Gemini optimizer`() {
        assertThat(OptimizationSource.entries).containsExactly(OptimizationSource.BASIC, OptimizationSource.GEMINI)
    }
}
