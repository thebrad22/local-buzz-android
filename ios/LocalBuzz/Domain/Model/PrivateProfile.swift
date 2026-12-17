import Foundation

/// Structured notification-preferences map — `users/{uid}/private/profile.notificationPreferences`.
/// Mirrors Android's `NotificationPreferences`.
struct NotificationPreferences: Equatable {
    var savedEventReminders: Bool = true
    var eventChanges: Bool = true
    var expiringSpecials: Bool = true
    var weekendRecommendations: Bool = true
    var buzzReplies: Bool = true
    var businessVerification: Bool = true
    var businessPostExpiration: Bool = true
    var tripReminders: Bool = true
    var marketing: Bool = false
}

/// `users/{uid}/private/profile` — owner-only. Never copy `dateOfBirth` or
/// `gender` into `PublicProfile` or any publicly readable document
/// (`APP_SPEC.md` §8, `SECURITY.md`). Mirrors Android's `PrivateProfile`.
struct PrivateProfile {
    static let minSearchRadiusMiles = 1
    static let maxSearchRadiusMiles = 100
    static let maxInterests = 20
    static let maxRecentLocations = 10

    let uid: String
    let schemaVersion: Int
    let dateOfBirth: String?
    let gender: String?
    let homeLocationLabel: String?
    let homeGeo: GeoLocation?
    let homeGeohash: String?
    let homeCity: String?
    let homeState: String?
    let homeCountry: String?
    let timezone: String?
    let searchRadiusMiles: Int
    let interests: [String]
    let notificationPreferences: NotificationPreferences
    let recentLocationLabels: [String]
    let createdAt: Date?
    let updatedAt: Date?
}
