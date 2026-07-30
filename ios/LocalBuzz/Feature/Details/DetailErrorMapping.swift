import Foundation

/// Safe, user-facing text for a detail screen's main-document load failure —
/// same spirit as `toHomeErrorMessage`, but this screen also distinguishes a
/// *retryable* failure (network/backend — `ErrorState` + Retry) from a
/// *permanent* one (the document is gone or off-limits — `DetailUnavailableState`,
/// no retry; see `isPermanentlyUnavailable`). Mirrors Android's
/// `feature.details.toDetailErrorMessage`.
extension DomainError {
    func toDetailErrorMessage() -> String {
        switch self {
        case .notAuthenticated: return "Sign in to view this."
        case .permissionDenied: return "You don't have permission to view this."
        case .notFound: return "This item is no longer available."
        case .validation(let message): return message
        case .conflict: return "Something changed — try again."
        case .network: return "Network problem — check your connection and try again."
        case .offline: return "You're offline and this item isn't saved for offline viewing."
        case .quotaExceeded: return "Too many requests — try again shortly."
        case .backendUnavailable: return "LocalBuzz is temporarily unavailable. Try again shortly."
        case .unknown: return "Something went wrong. Try again."
        case .invalidCredentials, .emailAlreadyInUse, .weakPassword, .userDisabled,
             .tooManyRequests, .requiresRecentLogin, .cancelled:
            return "Something went wrong. Try again."
        }
    }

    func debugDetailsOrNull() -> String? {
        if case .unknown(let message) = self { return message }
        return nil
    }

    /// `.notFound`/`.permissionDenied` mean retrying the exact same read will
    /// fail the exact same way — every other error is transient and worth a
    /// Retry button.
    var isPermanentlyUnavailable: Bool {
        self == .notFound || self == .permissionDenied
    }
}

/// Similar-content section state, shared by Event/Special detail's rails.
/// Deliberately collapses "the query failed" and "there were no results" into
/// the same `.unavailable` state — the section simply doesn't render either
/// way (`APP_SPEC.md`: "never let a similar-content failure break the main
/// detail screen"). No retry surface on purpose. Mirrors Android's
/// `SimilarContentState`.
enum SimilarContentState<T> {
    case loading
    case content([T])
    case unavailable
}
