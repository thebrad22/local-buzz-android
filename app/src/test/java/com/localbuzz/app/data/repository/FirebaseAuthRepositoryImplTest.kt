package com.localbuzz.app.data.repository

import com.google.common.truth.Truth.assertThat
import com.google.firebase.auth.FirebaseAuth
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FakeFirebaseAvailability
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

private class FakeDispatcherProvider(dispatcher: CoroutineDispatcher) : DispatcherProvider {
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val main: CoroutineDispatcher = dispatcher
}

class FirebaseAuthRepositoryImplTest {

    private fun repository(auth: FirebaseAuth = mock(), configured: Boolean = true) = FirebaseAuthRepositoryImpl(
        firebaseAvailability = FakeFirebaseAvailability(isConfigured = configured),
        authLazy = Lazy { auth },
        dispatcherProvider = FakeDispatcherProvider(Dispatchers.Unconfined),
    )

    @Test
    fun `currentUser returns null and never touches FirebaseAuth when not configured`() {
        val repository = FirebaseAuthRepositoryImpl(
            firebaseAvailability = FakeFirebaseAvailability(isConfigured = false),
            authLazy = Lazy { error("must not be called when not configured") },
            dispatcherProvider = FakeDispatcherProvider(Dispatchers.Unconfined),
        )
        assertThat(repository.currentUser()).isNull()
    }

    @Test
    fun `sendEmailVerification fails with NotAuthenticated when there is no current user`() = runTest {
        val auth = mock<FirebaseAuth>()
        whenever(auth.currentUser).thenReturn(null)
        val result = repository(auth).sendEmailVerification()
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotAuthenticated))
    }

    @Test
    fun `reloadCurrentUser fails with NotAuthenticated when there is no current user`() = runTest {
        val auth = mock<FirebaseAuth>()
        whenever(auth.currentUser).thenReturn(null)
        val result = repository(auth).reloadCurrentUser()
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotAuthenticated))
    }

    @Test
    fun `deleteAccount fails with NotAuthenticated when there is no current user`() = runTest {
        val auth = mock<FirebaseAuth>()
        whenever(auth.currentUser).thenReturn(null)
        val result = repository(auth).deleteAccount()
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotAuthenticated))
    }

    @Test
    fun `reauthenticateWithEmail fails with NotAuthenticated when there is no current user`() = runTest {
        val auth = mock<FirebaseAuth>()
        whenever(auth.currentUser).thenReturn(null)
        val result = repository(auth).reauthenticateWithEmail("a@b.com", "password123")
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotAuthenticated))
    }

    @Test
    fun `every method fails with BackendUnavailable when Firebase is not configured`() = runTest {
        val repository = repository(configured = false)
        assertThat(repository.sendEmailVerification()).isEqualTo(DomainResult.Failure(DomainError.BackendUnavailable))
        assertThat(repository.reloadCurrentUser()).isEqualTo(DomainResult.Failure(DomainError.BackendUnavailable))
        assertThat(repository.deleteAccount()).isEqualTo(DomainResult.Failure(DomainError.BackendUnavailable))
        assertThat(repository.signOut()).isEqualTo(DomainResult.Failure(DomainError.BackendUnavailable))
    }

    @Test
    fun `observeAuthState emits Error and completes when not configured`() = runTest {
        val repository = repository(configured = false)
        val states = repository.observeAuthState().toList()
        assertThat(states).hasSize(1)
        assertThat((states.first() as com.localbuzz.app.domain.model.AuthState.Error).error)
            .isEqualTo(DomainError.BackendUnavailable)
    }
}
