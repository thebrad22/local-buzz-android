package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import kotlinx.coroutines.flow.Flow

/**
 * The only place Firebase Auth is touched outside `data/repository` —
 * feature code depends on this and never on `FirebaseAuth`/`FirebaseUser`
 * directly (AUTH_SETUP.md). Every method returns a typed [DomainResult]
 * instead of throwing.
 */
interface AuthRepository {
    /** Emits [AuthState.Initializing] once at collection start, then mirrors
     * Firebase Auth's own `AuthStateListener` — see that sealed type's doc
     * comment for the full state list. */
    fun observeAuthState(): Flow<AuthState>

    suspend fun registerWithEmail(email: String, password: String): DomainResult<AuthUser>
    suspend fun signInWithEmail(email: String, password: String): DomainResult<AuthUser>

    /** [googleIdToken] is the ID token string already extracted from a
     * Credential Manager `GoogleIdTokenCredential` — Credential Manager's own
     * types never reach this interface (extraction happens at the ViewModel/
     * `GoogleSignInController` boundary, mirroring "no raw FirebaseUser
     * outside data layer" applied to the credential type too). */
    suspend fun signInWithGoogle(googleIdToken: String): DomainResult<AuthUser>

    suspend fun sendEmailVerification(): DomainResult<Unit>

    /** Reloads the Firebase user from the server — the only way
     * `isEmailVerified` is ever trusted (never inferred from having sent a
     * verification email). */
    suspend fun reloadCurrentUser(): DomainResult<AuthUser>

    suspend fun sendPasswordReset(email: String): DomainResult<Unit>
    suspend fun signOut(): DomainResult<Unit>

    /** Deletes only the Firebase Auth account — application-data cleanup is a
     * separate, not-yet-built backend workflow (`accountDeletionRequests`,
     * see APP_SPEC.md §4.6); never call this as a stand-in for full account
     * deletion. */
    suspend fun deleteAccount(): DomainResult<Unit>

    suspend fun reauthenticateWithEmail(email: String, password: String): DomainResult<Unit>
    suspend fun reauthenticateWithGoogle(googleIdToken: String): DomainResult<Unit>

    /** Synchronous, non-suspending snapshot of the current session — for
     * call sites that just need a uid and don't want to collect a Flow. */
    fun currentUser(): AuthUser?
}
