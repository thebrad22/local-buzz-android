import FirebaseFirestore
import Foundation

/// `Codable` mirror of `users/{uid}/private/profile.notificationPreferences`.
/// Mirrors Android's `NotificationPreferencesDto`.
struct NotificationPreferencesDto: Codable {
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

/// `Codable` mirror of `users/{uid}/private/profile`. Mirrors Android's `PrivateProfileDto`.
struct PrivateProfileDto: Codable {
    static let currentSchemaVersion = 1

    var schemaVersion: Int = PrivateProfileDto.currentSchemaVersion
    var dateOfBirth: String?
    var gender: String?
    var homeLocationLabel: String?
    var homeGeo: GeoPoint?
    var homeGeohash: String?
    var homeCity: String?
    var homeState: String?
    var homeCountry: String?
    var timezone: String?
    var searchRadiusMiles: Int = 25
    var interests: [String] = []
    var notificationPreferences: NotificationPreferencesDto = NotificationPreferencesDto()
    var recentLocationLabels: [String] = []
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
}
