import Foundation

/// A small, honest mapping from `DomainError` to user-facing copy, never a
/// raw exception message. Mirrors Android's `feature.explore.ExploreErrorMapping`.
extension DomainError {
    func toExploreErrorMessage() -> String {
        switch self {
        case .network: return "No internet connection. Check your network and try again."
        case .offline: return "You're offline. Reconnect and try again."
        case .backendUnavailable: return "LocalBuzz is temporarily unavailable. Try again shortly."
        case .notAuthenticated: return "Sign in to see this."
        case .permissionDenied: return "You don't have access to this."
        case .quotaExceeded: return "Too many requests right now. Try again in a moment."
        default: return "Couldn't load results. Check your connection and try again."
        }
    }
}
