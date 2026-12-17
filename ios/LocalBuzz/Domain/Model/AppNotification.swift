import Foundation

/// An in-app notification-feed item — `notifications/{uid}/items/{id}`,
/// server-created only. Mirrors Android's `AppNotification`.
struct AppNotification: Equatable, Identifiable {
    let id: String
    let uid: String
    var schemaVersion: Int = 1
    let type: String
    let title: String
    var body: String?
    var imageUrl: String?
    var deepLink: String?
    var data: [String: String] = [:]
    var readAt: Date?
    var createdAt: Date?
    var expiresAt: Date?

    var isUnread: Bool { readAt == nil }
}

/// Notification `type` values (`NOTIFICATIONS.md`) — verbatim from Android's `NotificationTypes`.
enum NotificationTypes {
    static let eventReminder = "event_reminder"
    static let eventUpdated = "event_updated"
    static let eventCancelled = "event_cancelled"
    static let specialExpiring = "special_expiring"
    static let weekendRecommendation = "weekend_recommendation"
    static let buzzReply = "buzz_reply"
    static let buzzReaction = "buzz_reaction"
    static let businessVerification = "business_verification"
    static let businessPostExpiring = "business_post_expiring"
    static let tripReminder = "trip_reminder"
    static let dataExportReady = "data_export_ready"
    static let accountDeletionUpdate = "account_deletion_update"
}

/// Where a notification (feed row or push tap) leads. Resolved only from the
/// allowlisted `type` + IDs — a raw `deepLink` URL from the payload is never
/// opened. Mirrors Android's `NotificationDestination`.
enum NotificationDestination: Equatable {
    case event(eventId: String)
    case special(specialId: String)
    case buzzThread(channelId: String, messageId: String)
    case business(businessId: String)
    case trip(tripId: String)
    case accountArea
    case unresolvable
}

func resolveNotificationDestination(type: String, data: [String: String]) -> NotificationDestination {
    func value(_ key: String) -> String? {
        guard let raw = data[key]?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty else { return nil }
        return raw
    }
    switch type {
    case NotificationTypes.eventReminder, NotificationTypes.eventUpdated, NotificationTypes.eventCancelled:
        return value("eventId").map { .event(eventId: $0) } ?? .unresolvable
    case NotificationTypes.specialExpiring:
        return value("specialId").map { .special(specialId: $0) } ?? .unresolvable
    case NotificationTypes.weekendRecommendation:
        if let eventId = value("eventId") { return .event(eventId: eventId) }
        if let specialId = value("specialId") { return .special(specialId: specialId) }
        return .unresolvable
    case NotificationTypes.buzzReply, NotificationTypes.buzzReaction:
        if let channelId = value("channelId"), let messageId = value("messageId") {
            return .buzzThread(channelId: channelId, messageId: messageId)
        }
        return .unresolvable
    case NotificationTypes.businessVerification, NotificationTypes.businessPostExpiring:
        return value("businessId").map { .business(businessId: $0) } ?? .unresolvable
    case NotificationTypes.tripReminder:
        return value("tripId").map { .trip(tripId: $0) } ?? .unresolvable
    case NotificationTypes.dataExportReady, NotificationTypes.accountDeletionUpdate:
        return .accountArea
    default:
        return .unresolvable
    }
}

/// "Just now" / "{m}m ago" / "{h}h ago" / "{d}d ago" / medium date.
/// Mirrors Android's `NotificationTimeFormatter`.
enum NotificationTimeFormatter {
    static func format(_ createdAt: Date?, now: Date = Date(), locale: Locale = .current, timeZone: TimeZone = .current) -> String {
        guard let createdAt else { return "" }
        let seconds = now.timeIntervalSince(createdAt)
        if seconds < 60 { return "Just now" }
        let minutes = Int(seconds / 60)
        if minutes < 60 { return "\(minutes)m ago" }
        let hours = minutes / 60
        if hours < 24 { return "\(hours)h ago" }
        let days = hours / 24
        if days < 7 { return "\(days)d ago" }
        let formatter = DateFormatter()
        formatter.locale = locale
        formatter.timeZone = timeZone
        formatter.dateStyle = .medium
        formatter.timeStyle = .none
        return formatter.string(from: createdAt)
    }
}
