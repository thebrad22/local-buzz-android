package com.localbuzz.app.domain.usecase.trips

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.feature.trips.FakeTripRepository
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ReorderTripItemsUseCaseTest {

    @Test
    fun `assigns sequential sortOrder values matching the given order, in one batched call`() = runTest {
        val repository = FakeTripRepository()
        val useCase = ReorderTripItemsUseCase(repository)

        val result = useCase("trip-1", listOf("c", "a", "b"))

        assertThat(result).isInstanceOf(DomainResult.Success::class.java)
        assertThat(repository.batchUpdateSortOrdersCalls).hasSize(1)
        assertThat(repository.batchUpdateSortOrdersCalls.single()).containsExactly("c" to 0, "a" to 1, "b" to 2).inOrder()
    }

    @Test
    fun `propagates a repository failure`() = runTest {
        val repository = FakeTripRepository().apply { batchUpdateSortOrdersResult = DomainResult.Failure(DomainError.Offline) }
        val useCase = ReorderTripItemsUseCase(repository)

        val result = useCase("trip-1", listOf("a", "b"))

        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.Offline))
    }
}
