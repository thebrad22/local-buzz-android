import Foundation

/// Safe, user-facing text for every `DomainError` Home's repository calls can
/// produce — never the raw Firebase exception message (`APP_SPEC.md` §9).
/// For `.unknown` (which is where a missing-Firestore-index exception
/// surfaces), the raw message is shown separately as `ErrorState`'s
/// debug-only `debugDetails`, never folded into this safe string. Mirrors
/// Android's `feature.home.toHomeErrorMessage`.
extension DomainError {
    func toHomeErrorMessage() -> String {
        switch self {
        case .notAuthenticated: return "Sign in to see personalized results."
        case .permissionDenied: return "You don't have access to this content."
        case .notFound: return "That content is no longer available."
        case .validation(let message): return message
        case .conflict: return "Something changed — try refreshing."
        case .network: return "Network problem — check your connection and try again."
        case .offline: return "You're offline and we don't have saved results to show yet."
        case .quotaExceeded: return "Too many requests — try again shortly."
        case .backendUnavailable: return "LocalBuzz is temporarily unavailable. Try again shortly."
        case .unknown: return "Something went wrong. Try again."
        case .invalidCredentials, .emailAlreadyInUse, .weakPassword, .userDisabled,
             .tooManyRequests, .requiresRecentLogin, .cancelled:
            return "Something went wrong. Try again."
        }
    }

    /// Only `.unknown` carries a raw backend message — everything else
    /// already has a specific, safe case above.
    func debugDetailsOrNil() -> String? {
        if case .unknown(let message) = self { return message }
        return nil
    }
}
