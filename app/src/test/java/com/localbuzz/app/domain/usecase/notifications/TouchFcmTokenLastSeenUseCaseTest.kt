package com.localbuzz.app.domain.usecase.notifications

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform
import com.localbuzz.app.domain.model.FcmTokenInfo
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Test

class TouchFcmTokenLastSeenUseCaseTest {

    private val now = Instant.parse("2026-07-25T12:00:00Z")
    private val fixedClock = Clock.fixed(now, ZoneOffset.UTC)

    private fun tokenInfo(lastSeenAt: Instant?) = FcmTokenInfo(
        id = "token-1",
        uid = "user-1",
        schemaVersion = 1,
        token = "raw-token",
        platform = FcmPlatform.ANDROID,
        appVersion = "1.0",
        deviceLabel = "Pixel",
        createdAt = now,
        updatedAt = now,
        lastSeenAt = lastSeenAt,
    )

    @Test
    fun `touches lastSeen when there's no existing token doc`() = runTest {
        val repository = FakeFcmTokenRepository()
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository, fixedClock)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Success(Unit))
        assertThat(repository.lastTouchedUid).isEqualTo("user-1")
        assertThat(repository.lastTouchedTokenId).isNotEmpty()
        assertThat(repository.touchCallCount).isEqualTo(1)
    }

    @Test
    fun `touches lastSeen when the existing value has no lastSeenAt yet`() = runTest {
        val repository = FakeFcmTokenRepository().apply {
            getTokenResult = DomainResult.Success(tokenInfo(lastSeenAt = null))
        }
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository, fixedClock)

        useCase("user-1")

        assertThat(repository.touchCallCount).isEqualTo(1)
    }

    @Test
    fun `skips the write when lastSeenAt is within the throttle window`() = runTest {
        val repository = FakeFcmTokenRepository().apply {
            getTokenResult = DomainResult.Success(tokenInfo(lastSeenAt = now.minus(Duration.ofHours(1))))
        }
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository, fixedClock)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Success(Unit))
        assertThat(repository.touchCallCount).isEqualTo(0)
    }

    @Test
    fun `touches lastSeen again once the throttle window has elapsed`() = runTest {
        val repository = FakeFcmTokenRepository().apply {
            getTokenResult = DomainResult.Success(tokenInfo(lastSeenAt = now.minus(Duration.ofHours(5))))
        }
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository, fixedClock)

        useCase("user-1")

        assertThat(repository.touchCallCount).isEqualTo(1)
    }

    @Test
    fun `fails open and still touches when reading the existing token errors`() = runTest {
        val repository = FakeFcmTokenRepository().apply {
            getTokenResult = DomainResult.Failure(DomainError.Network)
        }
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository, fixedClock)

        useCase("user-1")

        assertThat(repository.touchCallCount).isEqualTo(1)
    }

    @Test
    fun `propagates a repository failure`() = runTest {
        val repository = FakeFcmTokenRepository().apply { touchResult = DomainResult.Failure(DomainError.Network) }
        val useCase = TouchFcmTokenLastSeenUseCase(FakeDeviceIdentifierStore(), repository, fixedClock)

        val result = useCase("user-1")

        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.Network))
    }
}
