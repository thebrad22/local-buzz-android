package com.localbuzz.app.feature.trips

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAuthRepository(private val uid: String?) : AuthRepository {
    override fun observeAuthState() = MutableStateFlow<AuthState>(AuthState.SignedOut)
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
    override fun currentUser(): AuthUser? = uid?.let {
        AuthUser(uid = it, email = "$it@example.com", isEmailVerified = true, displayName = null, photoUrl = null, signInMethods = emptySet())
    }
}
