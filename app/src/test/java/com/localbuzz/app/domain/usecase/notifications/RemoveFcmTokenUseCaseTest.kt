package com.localbuzz.app.domain.usecase.notifications

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RemoveFcmTokenUseCaseTest {

    @Test
    fun `deletes this device's derived tokenId`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCase = RemoveFcmTokenUseCase(FakeDeviceIdentifierStore(), repository)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Success(Unit))
        assertThat(repository.lastDeletedUid).isEqualTo("user-1")
        assertThat(repository.lastDeletedTokenId).isNotEmpty()
    }

    @Test
    fun `propagates a repository failure`() = runTest {
        val repository = FakeFcmTokenRepository().apply { deleteResult = DomainResult.Failure(DomainError.PermissionDenied) }
        val useCase = RemoveFcmTokenUseCase(FakeDeviceIdentifierStore(), repository)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.PermissionDenied))
    }
}
