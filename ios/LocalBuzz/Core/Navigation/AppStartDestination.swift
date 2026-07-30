import Foundation

/// Where Splash should send the user once startup resolves — the single,
/// shared decision point for every top-level transition (cold start, and
/// every post-action "resolve and route again" call: sign-in success,
/// registration success, "I have verified" confirmation, onboarding
/// completion, sign-out). Every screen that finishes such a transition
/// re-triggers `AppStartResolver` rather than choosing the next destination
/// itself, mirroring Android's `AppStartDestination`/`AuthAppStartStateRepository`
/// pattern (`core/navigation/AppStartDestination.kt`).
enum AppStartDestination: Equatable {
    case authentication
    case verifyEmail
    case onboarding
    case main
    case accountStatus
    case deletionPending
}
