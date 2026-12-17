import Foundation

/// Mirrors Android's `NotificationRepository`.
protocol NotificationRepository {
    /// Newest-first feed (`createdAt` desc), capped at `limit`.
    func observeNotifications(uid: String, limit: Int) -> AsyncStream<DomainResult<[AppNotification]>>
    func markNotificationRead(uid: String, notificationId: String) async -> DomainResult<Void>
}

enum FcmPlatform: String {
    case android, ios, web, unknown
}

/// Mirrors Android's `FcmTokenRepository`. Tokens live at `fcmTokens/{uid}/tokens/{tokenId}`.
protocol FcmTokenRepository {
    func registerToken(uid: String, tokenId: String, token: String, platform: FcmPlatform, appVersion: String?, deviceLabel: String?) async -> DomainResult<Void>
    /// The stored `lastSeenAt`, or nil when no document exists.
    func getLastSeenAt(uid: String, tokenId: String) async -> DomainResult<Date?>
    func touchLastSeen(uid: String, tokenId: String) async -> DomainResult<Void>
    func deleteToken(uid: String, tokenId: String) async -> DomainResult<Void>
}

/// Mirrors Android's `NotificationPreferencesDataSource`.
protocol NotificationPreferencesRepository {
    func observePreferences(uid: String) -> AsyncStream<DomainResult<NotificationPreferences>>
    func updatePreferences(uid: String, preferences: NotificationPreferences) async -> DomainResult<Void>
}
