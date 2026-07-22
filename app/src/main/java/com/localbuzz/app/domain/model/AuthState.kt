package com.localbuzz.app.domain.model

import com.localbuzz.app.domain.error.DomainError

/**
 * The full set of states `AuthRepository.observeAuthState()` can emit.
 * `AppStartStateRepository` composes this with [UserAccount] (onboarding
 * completion, account status) to resolve one `AppStartDestination` — see
 * that repository's doc comment. Email verification is never considered
 * complete until the Firebase user has actually been reloaded (never
 * inferred from the moment `sendEmailVerification()` was called).
 */
sealed interface AuthState {
    data object Initializing : AuthState
    data object SignedOut : AuthState
    data class SignedInUnverified(val user: AuthUser) : AuthState
    data class SignedInVerified(val user: AuthUser) : AuthState

    /** Firebase Auth itself reports the account disabled (distinct from a
     * Firestore-side [AccountStatus.SUSPENDED]/[AccountStatus.DISABLED],
     * which [UserAccount] carries separately). */
    data class Disabled(val user: AuthUser?) : AuthState
    data class Error(val error: DomainError) : AuthState
}
