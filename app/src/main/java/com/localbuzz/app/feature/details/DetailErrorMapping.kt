package com.localbuzz.app.feature.details

import com.localbuzz.app.domain.error.DomainError

/**
 * Safe, user-facing text for a detail screen's main-document load failure —
 * same source-of-truth spirit as `feature.home.HomeErrorMapping`, but this
 * screen also needs to distinguish a *retryable* failure (network/backend —
 * show `ErrorState` + Retry) from a *permanent* one (the document is gone or
 * off-limits — show `DetailUnavailableState`, retrying would fail the same
 * way). See [DomainError.isPermanentlyUnavailable].
 */
fun DomainError.toDetailErrorMessage(): String = when (this) {
    DomainError.NotAuthenticated -> "Sign in to view this."
    DomainError.PermissionDenied -> "You don't have permission to view this."
    DomainError.NotFound -> "This item is no longer available."
    is DomainError.Validation -> message
    DomainError.Conflict -> "Something changed — try again."
    DomainError.Network -> "Network problem — check your connection and try again."
    DomainError.Offline -> "You're offline and this item isn't saved for offline viewing."
    DomainError.QuotaExceeded -> "Too many requests — try again shortly."
    DomainError.BackendUnavailable -> "LocalBuzz is temporarily unavailable. Try again shortly."
    is DomainError.Unknown -> "Something went wrong. Try again."
    DomainError.InvalidCredentials,
    DomainError.EmailAlreadyInUse,
    DomainError.WeakPassword,
    DomainError.UserDisabled,
    DomainError.TooManyRequests,
    DomainError.RequiresRecentLogin,
    DomainError.Cancelled,
    -> "Something went wrong. Try again."
}

fun DomainError.debugDetailsOrNull(): String? = (this as? DomainError.Unknown)?.message

/** [DomainError.NotFound]/[DomainError.PermissionDenied] mean retrying the
 * exact same read will fail the exact same way (the document was removed,
 * or this account was never allowed to see it) — every other error is
 * transient and worth a Retry button. */
fun DomainError.isPermanentlyUnavailable(): Boolean =
    this == DomainError.NotFound || this == DomainError.PermissionDenied
