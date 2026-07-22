package com.localbuzz.app.feature.auth

import com.localbuzz.app.domain.error.DomainError

/**
 * Maps a repository failure to production-safe, user-facing copy for the
 * authentication screens — never a raw Firebase/exception message
 * (APP_SPEC.md §9, §6.1's "do not reveal more than Firebase already
 * exposes"). Kept as one shared function so Sign In/Create Account/Reset
 * Password/Verify Email show consistent wording for the same failure.
 */
fun DomainError.toAuthErrorMessage(): String = when (this) {
    DomainError.InvalidCredentials -> "That email or password isn't right. Try again."
    DomainError.EmailAlreadyInUse -> "An account already exists with that email. Try signing in instead."
    DomainError.WeakPassword -> "Choose a stronger password (at least 8 characters)."
    DomainError.UserDisabled -> "This account has been disabled. Contact support for help."
    DomainError.TooManyRequests -> "Too many attempts. Wait a moment and try again."
    DomainError.RequiresRecentLogin -> "For your security, sign in again before continuing."
    DomainError.Cancelled -> "" // Never shown — call sites treat Cancelled as a silent no-op.
    DomainError.NotAuthenticated -> "You've been signed out. Sign in again to continue."
    DomainError.PermissionDenied -> "You don't have permission to do that."
    DomainError.NotFound -> "We couldn't find that."
    is DomainError.Validation -> message
    DomainError.Conflict -> "That already exists."
    DomainError.Network -> "Couldn't reach the server. Check your connection and try again."
    DomainError.Offline -> "You're offline. Check your connection and try again."
    DomainError.QuotaExceeded -> "Too many requests right now. Try again shortly."
    DomainError.BackendUnavailable -> "This app isn't connected to a server yet."
    is DomainError.Unknown -> "Something went wrong. Please try again."
}
