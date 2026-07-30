import FirebaseCore
import Foundation

/// Reports whether Firebase is actually configured/initialized, without ever
/// throwing if it isn't. Every repository should query this before touching
/// any Firebase API, so a missing `GoogleService-Info.plist` degrades to an
/// honest "unavailable" state instead of crashing the app (`APP_SPEC.md` §6,
/// §9: never fabricate, never crash). Mirrors Android's `FirebaseAvailability`.
///
/// Unlike Android's `BuildConfig.FIREBASE_CONFIGURED` (a build-time flag set
/// by whether `google-services.json` was present at build time), this reads
/// `FirebaseApp.app()` directly — Xcode/SPM has no exact equivalent of a
/// Gradle-generated build-time constant here, so "configured" and
/// "initialized" collapse into one check on iOS (see `isInitialized()`'s
/// doc). Flagged for revisit if a future chunk needs the two states to
/// diverge (e.g. a debug build deliberately shipped without a plist).
protocol FirebaseAvailability {
    /// True when `GoogleService-Info.plist` was present and `FirebaseApp.configure()` has run.
    var isConfigured: Bool { get }

    /// Same signal as `isConfigured` on iOS today — kept as a separate method
    /// (rather than collapsing callers onto the property) so repository call
    /// sites read identically to Android's, which distinguishes the two.
    func isInitialized() -> Bool
}

final class DefaultFirebaseAvailability: FirebaseAvailability {
    var isConfigured: Bool { FirebaseApp.app() != nil }

    func isInitialized() -> Bool { FirebaseApp.app() != nil }
}
