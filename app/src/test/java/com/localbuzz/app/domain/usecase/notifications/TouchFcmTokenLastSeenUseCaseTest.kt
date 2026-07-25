package com.localbuzz.app.domain.usecase.notifications

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.test.runTest
import org.junit.Test

class TouchFcmTokenLastSeenUseCaseTest {

    @Test
    fun `touches lastSeen for this device's derived tokenId`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Success(Unit))
        assertThat(repository.lastTouchedUid).isEqualTo("user-1")
        assertThat(repository.lastTouchedTokenId).isNotEmpty()
    }

    @Test
    fun `propagates a repository failure`() = runTest {
        val repository = FakeFcmTokenRepository().apply { touchResult = DomainResult.Failure(DomainError.Network) }
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.Network))
    }
}
