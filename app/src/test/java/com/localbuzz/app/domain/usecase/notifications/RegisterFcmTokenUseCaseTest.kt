package com.localbuzz.app.domain.usecase.notifications

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RegisterFcmTokenUseCaseTest {

    @Test
    fun `registers the current token under a tokenId derived from the device id`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCase = RegisterFcmTokenUseCase(
            FakeFcmDeviceTokenProvider("token-abc"),
            FakeDeviceIdentifierStore(),
            repository,
        )

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Success(Unit))
        assertThat(repository.lastRegisteredToken).isEqualTo("token-abc")
        assertThat(repository.lastPlatform).isEqualTo(FcmPlatform.ANDROID)
        assertThat(repository.lastRegisteredTokenId).isNotEmpty()
    }

    @Test
    fun `the same device id always derives the same tokenId (idempotent across calls)`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCase = RegisterFcmTokenUseCase(
            FakeFcmDeviceTokenProvider("token-1"),
            FakeDeviceIdentifierStore("same-device"),
            repository,
        )

        useCase("user-1")
        val firstTokenId = repository.lastRegisteredTokenId
        useCase("user-1")
        val secondTokenId = repository.lastRegisteredTokenId

        assertThat(firstTokenId).isEqualTo(secondTokenId)
    }

    @Test
    fun `different device ids derive different tokenIds`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCaseA = RegisterFcmTokenUseCase(FakeFcmDeviceTokenProvider("t"), FakeDeviceIdentifierStore("device-a"), repository)
        val useCaseB = RegisterFcmTokenUseCase(FakeFcmDeviceTokenProvider("t"), FakeDeviceIdentifierStore("device-b"), repository)

        useCaseA("user-1")
        val tokenIdA = repository.lastRegisteredTokenId
        useCaseB("user-1")
        val tokenIdB = repository.lastRegisteredTokenId

        assertThat(tokenIdA).isNotEqualTo(tokenIdB)
    }

    @Test
    fun `a null device token resolves to a Failure instead of calling the repository`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCase = RegisterFcmTokenUseCase(FakeFcmDeviceTokenProvider(null), FakeDeviceIdentifierStore(), repository)

        val result = useCase("user-1")

        assertThat(result).isInstanceOf(DomainResult.Failure::class.java)
        assertThat((result as DomainResult.Failure).error).isInstanceOf(DomainError.Unknown::class.java)
        assertThat(repository.lastRegisteredTokenId).isNull()
    }
}
