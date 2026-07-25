package com.localbuzz.app.domain.usecase.trips

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.feature.trips.FakeTripRepository
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ApplyOptimizationProposalUseCaseTest {

    private fun change(itemId: String, previous: Int, proposed: Int) = TripOptimizationChange(
        itemId = itemId, type = TripOptimizationChangeType.REORDERED,
        previousDate = null, proposedDate = null, previousStartTime = null, proposedStartTime = null,
        previousSortOrder = previous, proposedSortOrder = proposed, rationale = "test",
    )

    @Test
    fun `apply writes each change's proposed sortOrder`() = runTest {
        val repository = FakeTripRepository()
        val useCase = ApplyOptimizationProposalUseCase(repository)
        val proposal = TripOptimizationProposal("trip-1", OptimizationSource.BASIC, listOf(change("a", 0, 1), change("b", 1, 0)), emptyList(), "test")

        val result = useCase.apply(proposal)

        assertThat(result).isInstanceOf(DomainResult.Success::class.java)
        assertThat(repository.batchUpdateSortOrdersCalls.single()).containsExactly("a" to 1, "b" to 0)
    }

    @Test
    fun `undo writes each change's previous sortOrder - reversing apply`() = runTest {
        val repository = FakeTripRepository()
        val useCase = ApplyOptimizationProposalUseCase(repository)
        val proposal = TripOptimizationProposal("trip-1", OptimizationSource.BASIC, listOf(change("a", 0, 1), change("b", 1, 0)), emptyList(), "test")

        useCase.undo(proposal)

        assertThat(repository.batchUpdateSortOrdersCalls.single()).containsExactly("a" to 0, "b" to 1)
    }

    @Test
    fun `applying an empty proposal never calls the repository`() = runTest {
        val repository = FakeTripRepository()
        val useCase = ApplyOptimizationProposalUseCase(repository)
        val proposal = TripOptimizationProposal("trip-1", OptimizationSource.BASIC, emptyList(), emptyList(), "no changes")

        useCase.apply(proposal)

        assertThat(repository.batchUpdateSortOrdersCalls).isEmpty()
    }
}
