import Foundation

/// Name and Location are the two mandatory decision points (`APP_SPEC.md`):
/// Name because a display name is required, Location because the user must
/// either resolve a real location or explicitly choose "Set location
/// later" — both distinct from silently missing data. Every other step is
/// freely skippable. Mirrors Android's `OnboardingStep` enum.
enum OnboardingStep: Int, CaseIterable {
    case namePhoto = 0
    case location = 1
    case searchRadius = 2
    case interests = 3
    case optionalDetails = 4
    case notifications = 5
    case review = 6
    case completion = 7

    static let totalSteps = 8

    var isSkippable: Bool {
        switch self {
        case .namePhoto, .location, .review, .completion: return false
        case .searchRadius, .interests, .optionalDetails, .notifications: return true
        }
    }
}

/// Whether the OS has ever been asked for notification permission and what
/// it said — distinct from `LocationPermissionState` since it's a different
/// runtime-permission flow with its own rules. Mirrors Android's
/// `NotificationPermissionState` (`feature/onboarding/OnboardingUiState.kt`).
/// iOS has no SDK-version gate equivalent to Android's API 33 check (the
/// `UNUserNotificationCenter` authorization prompt exists on every supported
/// iOS 16+ version), so `.notApplicable` is unused here but kept for
/// call-site parity with Android's four-case switch.
enum NotificationPermissionState {
    case notApplicable
    case notRequested
    case granted
    case denied
}
