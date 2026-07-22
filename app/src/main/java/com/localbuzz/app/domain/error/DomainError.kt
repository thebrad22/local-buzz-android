package com.localbuzz.app.domain.error

/**
 * Every repository failure maps to one of these, never a raw Firebase
 * exception — feature code (and its UI) depends only on this type, so
 * swapping the backend or adding a new Firebase failure mode never touches
 * a call site (APP_SPEC.md §9: honest, actionable error states; never a raw
 * backend message shown to the user).
 */
sealed interface DomainError {
    data object NotAuthenticated : DomainError
    data object PermissionDenied : DomainError
    data object NotFound : DomainError

    /** [message] is a safe, already-user-appropriate description — never a raw exception message. */
    data class Validation(val message: String) : DomainError
    data object Conflict : DomainError

    /** A request-level network problem (e.g. timed out) — distinct from being fully [Offline]. */
    data object Network : DomainError

    /** No local network / Firestore can't reach the backend and no cache satisfies the request. */
    data object Offline : DomainError
    data object QuotaExceeded : DomainError

    /** The backend service itself is unavailable (vs. the caller being offline). */
    data object BackendUnavailable : DomainError
    data class Unknown(val message: String? = null) : DomainError

    // ---- Authentication-specific (APP_SPEC.md §6.1) ----

    /** Wrong password, unknown email, or malformed credential for email/password
     * sign-in — deliberately one case, since modern Firebase Auth itself no
     * longer distinguishes "wrong password" from "no such user" (never reveal
     * more than Firebase already exposes). */
    data object InvalidCredentials : DomainError
    data object EmailAlreadyInUse : DomainError
    data object WeakPassword : DomainError

    /** Firebase Auth reports the account disabled — distinct from Firestore's
     * [com.localbuzz.app.domain.model.AccountStatus], which routing composes
     * separately (see AppStartStateRepository). */
    data object UserDisabled : DomainError
    data object TooManyRequests : DomainError

    /** Sign-out + fresh sign-in required before a sensitive action (delete
     * account, change email) — Firebase's own recent-login requirement. */
    data object RequiresRecentLogin : DomainError

    /** The user dismissed a system credential/account picker — never shown as
     * an error banner (APP_SPEC.md: "handle cancellation without an error"). */
    data object Cancelled : DomainError
}
