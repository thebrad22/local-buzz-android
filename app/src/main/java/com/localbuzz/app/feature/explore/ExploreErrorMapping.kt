package com.localbuzz.app.feature.explore

import com.localbuzz.app.domain.error.DomainError

/** Mirrors `feature.home`'s per-feature error-mapping convention -- a small,
 * honest mapping from [DomainError] to user-facing copy, never a raw
 * exception message. */
fun DomainError.toExploreErrorMessage(): String = when (this) {
    DomainError.Network -> "No internet connection. Check your network and try again."
    DomainError.Offline -> "You're offline. Reconnect and try again."
    DomainError.BackendUnavailable -> "LocalBuzz is temporarily unavailable. Try again shortly."
    DomainError.NotAuthenticated -> "Sign in to see this."
    DomainError.PermissionDenied -> "You don't have access to this."
    DomainError.QuotaExceeded -> "Too many requests right now. Try again in a moment."
    else -> "Couldn't load results. Check your connection and try again."
}
