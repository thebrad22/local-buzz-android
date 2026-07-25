package com.localbuzz.app.core.billing.revenuecat

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.SignInMethod
import com.localbuzz.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Controllable [AuthRepository] fake for [RevenueCatIdentityCoordinator]
 * tests — unlike `feature.trips.FakeAuthRepository` (fixed at `SignedOut`),
 * this one lets a test push a sequence of [AuthState] values to exercise
 * sign-in/account-switch/sign-out transitions. */
class FakeAuthStateAuthRepository(initial: AuthState = AuthState.SignedOut) : AuthRepository {
    private val state = MutableStateFlow(initial)

    fun emit(newState: AuthState) {
        state.value = newState
    }

    override fun observeAuthState(): StateFlow<AuthState> = state

    override suspend fun registerWithEmail(email: String, password: String): DomainResult<AuthUser> = error("not used")
    override suspend fun signInWithEmail(email: String, password: String): DomainResult<AuthUser> = error("not used")
    override suspend fun signInWithGoogle(googleIdToken: String): DomainResult<AuthUser> = error("not used")
    override suspend fun sendEmailVerification(): DomainResult<Unit> = error("not used")
    override suspend fun reloadCurrentUser(): DomainResult<AuthUser> = error("not used")
    override suspend fun sendPasswordReset(email: String): DomainResult<Unit> = error("not used")
    override suspend fun signOut(): DomainResult<Unit> = error("not used")
    override suspend fun deleteAccount(): DomainResult<Unit> = error("not used")
    override suspend fun reauthenticateWithEmail(email: String, password: String): DomainResult<Unit> = error("not used")
    override suspend fun reauthenticateWithGoogle(googleIdToken: String): DomainResult<Unit> = error("not used")
    override fun currentUser(): AuthUser? = (state.value as? AuthState.SignedInVerified)?.user
        ?: (state.value as? AuthState.SignedInUnverified)?.user
}

fun verifiedUser(uid: String): AuthUser = AuthUser(
    uid = uid,
    email = "$uid@example.com",
    isEmailVerified = true,
    displayName = null,
    photoUrl = null,
    signInMethods = setOf(SignInMethod.EMAIL),
)
