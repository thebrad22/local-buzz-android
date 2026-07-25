package com.localbuzz.app.domain.usecase.trips.optimization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GeminiTripOptimizationModelsTest {

    private fun change(
        type: GeminiChangeType,
        proposedOrder: Int? = 1,
        previousDay: LocalDate? = LocalDate.of(2026, 8, 1),
        proposedDay: LocalDate? = LocalDate.of(2026, 8, 1),
    ) = GeminiTripOptimizationChange(
        itemId = "a",
        type = type,
        previousDay = previousDay,
        proposedDay = proposedDay,
        previousOrder = 0,
        proposedOrder = proposedOrder,
        rationale = "test",
    )

    @Test
    fun `reorder and move are applicable, everything else is informational only`() {
        assertTrue(change(GeminiChangeType.REORDER).isApplicable)
        assertTrue(change(GeminiChangeType.MOVE).isApplicable)
        assertFalse(change(GeminiChangeType.KEEP).isApplicable)
        assertFalse(change(GeminiChangeType.SUGGEST_REMOVAL).isApplicable)
        assertFalse(change(GeminiChangeType.SUGGEST_ALTERNATIVE).isApplicable)
        assertFalse(change(GeminiChangeType.ADD_OPTIONAL_BREAK).isApplicable)
    }

    @Test
    fun `a change with no proposed order is never applicable`() {
        assertFalse(change(GeminiChangeType.REORDER, proposedOrder = null).isApplicable)
    }

    @Test
    fun `movesDay is true only when proposed day differs from previous day`() {
        assertFalse(change(GeminiChangeType.REORDER, previousDay = LocalDate.of(2026, 8, 1), proposedDay = LocalDate.of(2026, 8, 1)).movesDay)
        assertTrue(change(GeminiChangeType.MOVE, previousDay = LocalDate.of(2026, 8, 1), proposedDay = LocalDate.of(2026, 8, 2)).movesDay)
    }

    @Test
    fun `proposal isEmpty reflects only applicable changes`() {
        val proposal = GeminiTripOptimizationProposal(
            proposalId = "p1", tripId = "t1", generatedAt = "now", model = "basic", usedFallback = false, itemsVersion = "1:0",
            dayPlans = emptyList(),
            changes = listOf(change(GeminiChangeType.SUGGEST_REMOVAL)),
            warnings = emptyList(), alternatives = emptyList(), summary = "s", limitations = emptyList(),
            quota = GeminiOptimizationQuota(used = 1, limit = 1),
        )
        assertTrue(proposal.isEmpty)
        assertEquals(0, proposal.applicableChanges.size)
    }

    @Test
    fun `GeminiChangeType and GeminiWarningType fromValue fall back to UNKNOWN for unrecognized values`() {
        assertEquals(GeminiChangeType.UNKNOWN, GeminiChangeType.fromValue("not-a-real-type"))
        assertEquals(GeminiWarningType.UNKNOWN, GeminiWarningType.fromValue(null))
    }

    @Test
    fun `quota remaining never goes negative`() {
        assertEquals(0, GeminiOptimizationQuota(used = 5, limit = 1).remaining)
        assertEquals(9, GeminiOptimizationQuota(used = 1, limit = 10).remaining)
    }
}
