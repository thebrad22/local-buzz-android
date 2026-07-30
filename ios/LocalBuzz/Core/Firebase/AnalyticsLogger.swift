import FirebaseAnalytics
import Foundation

/// Feature code logs through this protocol, never `Analytics` directly — so
/// it behaves identically (a safe no-op) whether Firebase is configured or
/// not. Never pass sensitive data (precise location, private profile fields,
/// payment identifiers) as a parameter. Mirrors Android's
/// `core.firebase.AnalyticsLogger`.
protocol AnalyticsLogger {
    func logEvent(_ name: String, params: [String: String])
}

extension AnalyticsLogger {
    func logEvent(_ name: String) { logEvent(name, params: [:]) }
}

final class DefaultAnalyticsLogger: AnalyticsLogger {
    private let firebaseAvailability: FirebaseAvailability

    init(firebaseAvailability: FirebaseAvailability) {
        self.firebaseAvailability = firebaseAvailability
    }

    func logEvent(_ name: String, params: [String: String]) {
        guard firebaseAvailability.isConfigured else { return }
        Analytics.logEvent(name, parameters: params)
    }
}
