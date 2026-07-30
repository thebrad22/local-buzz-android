import Foundation

/// Every repository failure maps to one of these, never a raw Firebase
/// error — feature code (and its UI) depends only on this type, so swapping
/// the backend or adding a new Firebase failure mode never touches a call
/// site (`APP_SPEC.md` §9: honest, actionable error states; never a raw
/// backend message shown to the user). Mirrors Android's `DomainError`
/// sealed interface (`domain/error/DomainError.kt`).
enum DomainError: Equatable {
    case notAuthenticated
    case permissionDenied
    case notFound

    /// `message` is a safe, already-user-appropriate description — never a raw exception message.
    case validation(message: String)
    case conflict

    /// A request-level network problem (e.g. timed out) — distinct from being fully `.offline`.
    case network

    /// No local network / Firestore can't reach the backend and no cache satisfies the request.
    case offline
    case quotaExceeded

    /// The backend service itself is unavailable (vs. the caller being offline).
    case backendUnavailable
    case unknown(message: String?)

    // MARK: Authentication-specific (APP_SPEC.md §6.1)

    /// Wrong password, unknown email, or malformed credential for email/password
    /// sign-in — deliberately one case, since modern Firebase Auth itself no
    /// longer distinguishes "wrong password" from "no such user" (never reveal
    /// more than Firebase already exposes).
    case invalidCredentials
    case emailAlreadyInUse
    case weakPassword

    /// Firebase Auth reports the account disabled — distinct from Firestore's
    /// `AccountStatus`, which routing composes separately.
    case userDisabled
    case tooManyRequests

    /// Sign-out + fresh sign-in required before a sensitive action (delete
    /// account, change email) — Firebase's own recent-login requirement.
    case requiresRecentLogin

    /// The user dismissed a system credential/account picker — never shown as
    /// an error banner (`APP_SPEC.md`: "handle cancellation without an error").
    case cancelled
}
