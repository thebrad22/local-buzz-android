import Foundation

/// Maps a repository failure to production-safe, user-facing copy for the
/// authentication screens — never a raw Firebase/exception message
/// (`APP_SPEC.md` §9, §6.1's "do not reveal more than Firebase already
/// exposes"). Kept as one shared function so Sign In/Create Account/Reset
/// Password/Verify Email/Onboarding show consistent wording for the same
/// failure. Mirrors Android's `DomainError.toAuthErrorMessage()`
/// (`feature/auth/AuthErrorMessages.kt`).
extension DomainError {
    func toAuthErrorMessage() -> String {
        switch self {
        case .invalidCredentials: return "That email or password isn't right. Try again."
        case .emailAlreadyInUse: return "An account already exists with that email. Try signing in instead."
        case .weakPassword: return "Choose a stronger password (at least 8 characters)."
        case .userDisabled: return "This account has been disabled. Contact support for help."
        case .tooManyRequests: return "Too many attempts. Wait a moment and try again."
        case .requiresRecentLogin: return "For your security, sign in again before continuing."
        // Never shown — call sites treat `.cancelled` as a silent no-op.
        case .cancelled: return ""
        case .notAuthenticated: return "You've been signed out. Sign in again to continue."
        case .permissionDenied: return "You don't have permission to do that."
        case .notFound: return "We couldn't find that."
        case let .validation(message): return message
        case .conflict: return "That already exists."
        case .network: return "Couldn't reach the server. Check your connection and try again."
        case .offline: return "You're offline. Check your connection and try again."
        case .quotaExceeded: return "Too many requests right now. Try again shortly."
        case .backendUnavailable: return "This app isn't connected to a server yet."
        case .unknown: return "Something went wrong. Please try again."
        }
    }
}
