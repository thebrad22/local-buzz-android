package com.localbuzz.app.data.repository

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.auth.authCall
import com.localbuzz.app.data.mapper.toAuthState
import com.localbuzz.app.data.mapper.toAuthUser
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.repository.AuthRepository
import dagger.Lazy
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAuthRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val authLazy: Lazy<FirebaseAuth>,
    private val dispatcherProvider: DispatcherProvider,
) : AuthRepository {

    override fun observeAuthState(): Flow<AuthState> = callbackFlow {
        if (!firebaseAvailability.isConfigured) {
            trySend(AuthState.Error(DomainError.BackendUnavailable))
            close()
            return@callbackFlow
        }
        trySend(AuthState.Initializing)
        val auth = authLazy.get()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser.toAuthState())
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.flowOn(dispatcherProvider.io)

    override suspend fun registerWithEmail(email: String, password: String): DomainResult<AuthUser> =
        authCall(firebaseAvailability, dispatcherProvider) {
            val result = authLazy.get().createUserWithEmailAndPassword(email, password).await()
            requireNotNull(result.user) { "Registration succeeded but returned no user." }.toAuthUser()
        }

    override suspend fun signInWithEmail(email: String, password: String): DomainResult<AuthUser> =
        authCall(firebaseAvailability, dispatcherProvider) {
            val result = authLazy.get().signInWithEmailAndPassword(email, password).await()
            requireNotNull(result.user) { "Sign-in succeeded but returned no user." }.toAuthUser()
        }

    override suspend fun signInWithGoogle(googleIdToken: String): DomainResult<AuthUser> =
        authCall(firebaseAvailability, dispatcherProvider) {
            val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val result = authLazy.get().signInWithCredential(credential).await()
            requireNotNull(result.user) { "Google sign-in succeeded but returned no user." }.toAuthUser()
        }

    override suspend fun sendEmailVerification(): DomainResult<Unit> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        val user = authLazy.get().currentUser ?: return DomainResult.Failure(DomainError.NotAuthenticated)
        return authCall(firebaseAvailability, dispatcherProvider) { user.sendEmailVerification().await() }
    }

    override suspend fun reloadCurrentUser(): DomainResult<AuthUser> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        val user = authLazy.get().currentUser ?: return DomainResult.Failure(DomainError.NotAuthenticated)
        return authCall(firebaseAvailability, dispatcherProvider) {
            user.reload().await()
            user.toAuthUser()
        }
    }

    override suspend fun sendPasswordReset(email: String): DomainResult<Unit> =
        authCall(firebaseAvailability, dispatcherProvider) {
            authLazy.get().sendPasswordResetEmail(email).await()
        }

    override suspend fun signOut(): DomainResult<Unit> =
        authCall(firebaseAvailability, dispatcherProvider) {
            authLazy.get().signOut()
        }

    override suspend fun deleteAccount(): DomainResult<Unit> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        val user = authLazy.get().currentUser ?: return DomainResult.Failure(DomainError.NotAuthenticated)
        return authCall(firebaseAvailability, dispatcherProvider) { user.delete().await() }
    }

    override suspend fun reauthenticateWithEmail(email: String, password: String): DomainResult<Unit> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        val user = authLazy.get().currentUser ?: return DomainResult.Failure(DomainError.NotAuthenticated)
        val credential = EmailAuthProvider.getCredential(email, password)
        return authCall(firebaseAvailability, dispatcherProvider) { user.reauthenticate(credential).await() }
    }

    override suspend fun reauthenticateWithGoogle(googleIdToken: String): DomainResult<Unit> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        val user = authLazy.get().currentUser ?: return DomainResult.Failure(DomainError.NotAuthenticated)
        val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
        return authCall(firebaseAvailability, dispatcherProvider) { user.reauthenticate(credential).await() }
    }

    override fun currentUser(): AuthUser? {
        if (!firebaseAvailability.isConfigured) return null
        return try {
            authLazy.get().currentUser?.toAuthUser()
        } catch (error: IllegalStateException) {
            null
        }
    }
}
