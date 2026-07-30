import Foundation

/// Coarse/fine location runtime-permission grant state — never requested
/// until the user taps "Use current location" (`APP_SPEC.md`). Mirrors
/// Android's `LocationPermissionState`.
enum LocationPermissionState {
    case notRequested
    case grantedPrecise
    case grantedApproximate
    case denied
    case deniedPermanently
}

/// The full outcome set of a "use my current location" attempt — a
/// dedicated enum rather than `DomainResult` because the onboarding UI
/// reacts differently to each case (e.g. permanently-denied shows a
/// Settings deep link; permission-denied does not), not just a generic error
/// banner. Mirrors Android's `LocationFetchResult`.
enum LocationFetchResult {
    case success(LocationSelection)
    case permissionDenied
    case permissionDeniedPermanently
    case servicesDisabled
    case unavailable
    case timeout
}
