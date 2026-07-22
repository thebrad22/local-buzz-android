package com.localbuzz.app.data.mapper

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.SignInMethod

/**
 * The one place a raw `FirebaseUser` is read — extracted as top-level
 * functions (not private methods on `FirebaseAuthRepositoryImpl`) so they're
 * directly unit-testable without a real Firebase Auth instance, matching
 * `mapCallableFailure`'s pattern in `FirebaseHealthRepositoryImpl`.
 */
fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
    uid = uid,
    email = email,
    isEmailVerified = isEmailVerified,
    displayName = displayName,
    photoUrl = photoUrl?.toString(),
    signInMethods = providerData.mapNotNullTo(mutableSetOf()) { info ->
        when (info.providerId) {
            EmailAuthProvider.PROVIDER_ID -> SignInMethod.EMAIL
            GoogleAuthProvider.PROVIDER_ID -> SignInMethod.GOOGLE
            else -> null
        }
    },
)

/** Maps the `FirebaseAuth.AuthStateListener` callback's `currentUser` to an
 * [AuthState] — [AuthState.Disabled] is never produced here (a cached
 * `FirebaseUser` has no client-visible "disabled" flag; that state is only
 * discoverable via a failed call mapping to [com.localbuzz.app.domain.error.DomainError.UserDisabled],
 * which sign-in call sites handle directly). */
fun FirebaseUser?.toAuthState(): AuthState = when {
    this == null -> AuthState.SignedOut
    isEmailVerified -> AuthState.SignedInVerified(toAuthUser())
    else -> AuthState.SignedInUnverified(toAuthUser())
}
