import Foundation

/// The full set of states `AuthRepository.observeAuthState()` can emit.
/// `AppStartStateRepository` (a later chunk) composes this with `UserAccount`
/// (onboarding completion, account status) to resolve one app-start
/// destination. Email verification is never considered complete until the
/// Firebase user has actually been reloaded (never inferred from the moment
/// `sendEmailVerification()` was called). Mirrors Android's `AuthState`.
enum AuthState {
    case initializing
    case signedOut
    case signedInUnverified(AuthUser)
    case signedInVerified(AuthUser)

    /// Firebase Auth itself reports the account disabled (distinct from a
    /// Firestore-side `AccountStatus.suspended`/`.disabled`, which
    /// `UserAccount` carries separately).
    case disabled(AuthUser?)
    case error(DomainError)
}
