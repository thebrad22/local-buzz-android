package com.localbuzz.app.core.billing.revenuecat

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.repository.FakeDispatcherProvider
import com.localbuzz.app.domain.model.AuthState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RevenueCatIdentityCoordinatorTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun coordinator(
        client: FakeRevenueCatClient,
        authRepository: FakeAuthStateAuthRepository,
        publicApiKey: String = "test_public_key",
    ) = RevenueCatIdentityCoordinator(
        context = context,
        client = client,
        authRepository = authRepository,
        publicApiKey = publicApiKey,
        dispatcherProvider = FakeDispatcherProvider(),
    )

    @Test
    fun `does nothing when no public key is configured`() = runTest {
        val client = FakeRevenueCatClient()
        val authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut)
        val sut = coordinator(client, authRepository, publicApiKey = "")

        sut.start()
        authRepository.emit(AuthState.SignedInVerified(verifiedUser("uid-1")))

        assertThat(client.configureCallCount).isEqualTo(0)
    }

    @Test
    fun `configures with Firebase uid as app user id on first sign-in`() = runTest {
        val client = FakeRevenueCatClient()
        val authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut)
        val sut = coordinator(client, authRepository)

        sut.start()
        authRepository.emit(AuthState.SignedInVerified(verifiedUser("uid-1")))

        assertThat(client.configureCallCount).isEqualTo(1)
        assertThat(client.lastConfiguredAppUserId).isEqualTo("uid-1")
    }

    @Test
    fun `logs in with the new uid on account switch without an intervening sign-out`() = runTest {
        val client = FakeRevenueCatClient()
        val authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut)
        val sut = coordinator(client, authRepository)
        sut.start()

        authRepository.emit(AuthState.SignedInVerified(verifiedUser("uid-1")))
        authRepository.emit(AuthState.SignedInVerified(verifiedUser("uid-2")))

        assertThat(client.loggedInUserIds).containsExactly("uid-2")
    }

    @Test
    fun `logs out when Firebase signs out, preventing entitlement leakage`() = runTest {
        val client = FakeRevenueCatClient()
        val authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut)
        val sut = coordinator(client, authRepository)
        sut.start()

        authRepository.emit(AuthState.SignedInVerified(verifiedUser("uid-1")))
        authRepository.emit(AuthState.SignedOut)

        assertThat(client.logOutCallCount).isEqualTo(1)
    }

    @Test
    fun `start is idempotent`() = runTest {
        val client = FakeRevenueCatClient()
        val authRepository = FakeAuthStateAuthRepository(initial = AuthState.SignedOut)
        val sut = coordinator(client, authRepository)

        sut.start()
        sut.start()
        authRepository.emit(AuthState.SignedInVerified(verifiedUser("uid-1")))

        assertThat(client.configureCallCount).isEqualTo(1)
    }
}
