package com.localbuzz.app.domain.usecase.trips.optimization

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.feature.trips.FakeTripRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Uses `feature.trips.FakeTripRepository` — Trips Core's own hand-written in-memory fake — rather than a second parallel fake, matching this codebase's "no Mockito/MockK" test-fake convention. */
class ApplyGeminiOptimizationProposalUseCaseTest {

    private fun item(
        id: String,
        sortOrder: Int,
        isFixed: Boolean = false,
        date: LocalDate? = LocalDate.of(2026, 8, 1),
        updatedAt: Instant? = Instant.ofEpochMilli(1_000),
    ) = TripItem(
        id = id,
        tripId = "trip-1",
        schemaVersion = 1,
        type = TripItemType.CUSTOM,
        eventId = null,
        externalEventSnapshot = null,
        title = "Item $id",
        date = date,
        startTime = "10:00",
        endTime = "11:00",
        timezone = null,
        venueName = null,
        address = null,
        geo = null,
        costLabel = null,
        sourceType = SourceType.USER_SUBMITTED,
        sourceUrl = null,
        sourceName = null,
        verificationStatus = EventVerificationStatus.UNVERIFIED,
        notes = null,
        sortOrder = sortOrder,
        isFixed = isFixed,
        createdAt = updatedAt,
        updatedAt = updatedAt,
    )

    private fun change(
        itemId: String,
        previousOrder: Int,
        proposedOrder: Int,
        previousDay: LocalDate? = LocalDate.of(2026, 8, 1),
        proposedDay: LocalDate? = LocalDate.of(2026, 8, 1),
        type: GeminiChangeType = GeminiChangeType.REORDER,
    ) = GeminiTripOptimizationChange(
        itemId = itemId,
        type = type,
        previousDay = previousDay,
        proposedDay = proposedDay,
        previousOrder = previousOrder,
        proposedOrder = proposedOrder,
        rationale = "test",
    )

    private fun proposal(itemsVersion: String, changes: List<GeminiTripOptimizationChange>) = GeminiTripOptimizationProposal(
        proposalId = "p1",
        tripId = "trip-1",
        generatedAt = "2026-07-24T00:00:00Z",
        model = "basic",
        usedFallback = false,
        itemsVersion = itemsVersion,
        dayPlans = emptyList(),
        changes = changes,
        warnings = emptyList(),
        alternatives = emptyList(),
        summary = "test",
        limitations = emptyList(),
        quota = GeminiOptimizationQuota(used = 1, limit = 1),
    )

    @Test
    fun `apply writes only selected, applicable changes via batched sortOrder update`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("a", sortOrder = 0), item("b", sortOrder = 1))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val itemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)
        val changes = listOf(change("a", previousOrder = 0, proposedOrder = 1), change("b", previousOrder = 1, proposedOrder = 0))

        val result = useCase.apply(proposal(itemsVersion, changes), selectedItemIds = setOf("a", "b"))

        assertTrue(result is DomainResult.Success)
        assertEquals(1, repository.batchUpdateSortOrdersCalls.size)
        assertEquals(setOf("a" to 1, "b" to 0), repository.batchUpdateSortOrdersCalls.single().toSet())
    }

    @Test
    fun `apply only writes selected items, not every applicable change`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("a", sortOrder = 0), item("b", sortOrder = 1))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val itemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)
        val changes = listOf(change("a", previousOrder = 0, proposedOrder = 1), change("b", previousOrder = 1, proposedOrder = 0))

        useCase.apply(proposal(itemsVersion, changes), selectedItemIds = setOf("a"))

        assertEquals(listOf("a" to 1), repository.batchUpdateSortOrdersCalls.single())
    }

    @Test
    fun `apply never writes a fixed item even if it appears selected`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("fixed", sortOrder = 0, isFixed = true))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val itemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)
        val changes = listOf(change("fixed", previousOrder = 0, proposedOrder = 5))

        val result = useCase.apply(proposal(itemsVersion, changes), selectedItemIds = setOf("fixed"))

        assertTrue(result is DomainResult.Success)
        assertTrue((result as DomainResult.Success).value.isEmpty)
        assertTrue(repository.batchUpdateSortOrdersCalls.isEmpty())
    }

    @Test
    fun `apply rejects a stale proposal without writing anything`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("a", sortOrder = 0))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val changes = listOf(change("a", previousOrder = 0, proposedOrder = 1))

        val result = useCase.apply(proposal("stale-version", changes), selectedItemIds = setOf("a"))

        assertEquals(DomainResult.Failure(DomainError.Conflict), result)
        assertTrue(repository.batchUpdateSortOrdersCalls.isEmpty())
    }

    @Test
    fun `apply writes a day move via updateTripItem, then sortOrder`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("a", sortOrder = 0, date = LocalDate.of(2026, 8, 1)))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val itemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)
        val changes = listOf(
            change(
                "a",
                previousOrder = 0,
                proposedOrder = 0,
                previousDay = LocalDate.of(2026, 8, 1),
                proposedDay = LocalDate.of(2026, 8, 2),
                type = GeminiChangeType.MOVE,
            ),
        )

        val result = useCase.apply(proposal(itemsVersion, changes), selectedItemIds = setOf("a"))

        assertTrue(result is DomainResult.Success)
        assertEquals(1, repository.batchUpdateSortOrdersCalls.size)
    }

    @Test
    fun `undo reverses an applied change back to its previous order`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("a", sortOrder = 1))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val itemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)
        val applied = AppliedGeminiOptimization(listOf(change("a", previousOrder = 0, proposedOrder = 1)))

        val result = useCase.undo(proposal(itemsVersion, applied.appliedChanges), applied)

        assertTrue(result is DomainResult.Success)
        assertEquals(listOf("a" to 0), repository.batchUpdateSortOrdersCalls.single())
    }

    @Test
    fun `applying an empty selection is a no-op success`() = runTest {
        val repository = FakeTripRepository()
        val items = listOf(item("a", sortOrder = 0))
        repository.seedItems("trip-1", items)
        val useCase = ApplyGeminiOptimizationProposalUseCase(repository)
        val itemsVersion = ApplyGeminiOptimizationProposalUseCase.computeItemsVersion(items)

        val result = useCase.apply(proposal(itemsVersion, emptyList()), selectedItemIds = emptySet())

        assertTrue(result is DomainResult.Success)
        assertTrue(repository.batchUpdateSortOrdersCalls.isEmpty())
    }
}
