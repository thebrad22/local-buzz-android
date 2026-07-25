package com.localbuzz.app.feature.home

import com.localbuzz.app.domain.error.DomainError

/**
 * Safe, user-facing text for every [DomainError] Home's repository calls can
 * produce — never the raw Firebase exception message (`APP_SPEC.md` §9).
 * For [DomainError.Unknown] (which is where a missing-Firestore-index
 * exception surfaces), the raw [DomainError.Unknown.message] is shown
 * separately as `ErrorState`'s debug-only `debugDetails`, never folded into
 * this safe string.
 */
fun DomainError.toHomeErrorMessage(): String = when (this) {
    DomainError.NotAuthenticated -> "Sign in to see personalized results."
    DomainError.PermissionDenied -> "You don't have access to this content."
    DomainError.NotFound -> "That content is no longer available."
    is DomainError.Validation -> message
    DomainError.Conflict -> "Something changed — try refreshing."
    DomainError.Network -> "Network problem — check your connection and try again."
    DomainError.Offline -> "You're offline and we don't have saved results to show yet."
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

/** Only [DomainError.Unknown] carries a raw backend message — everything
 * else already has a specific, safe case above. */
fun DomainError.debugDetailsOrNull(): String? = (this as? DomainError.Unknown)?.message
