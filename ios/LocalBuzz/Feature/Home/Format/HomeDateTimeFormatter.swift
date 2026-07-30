import Foundation

/// Card-facing date/time text — every function takes an explicit `TimeZone`
/// (the event's own zone), never the bare device timezone. Mirrors Android's
/// `feature.home.format.HomeDateTimeFormatter`.
enum HomeDateTimeFormatter {
    private static func formatter(_ format: String, zone: TimeZone) -> DateFormatter {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US")
        formatter.dateFormat = format
        formatter.timeZone = zone
        return formatter
    }

    /// (month abbreviation, day-of-month) for the small date badge on an
    /// event card, e.g. ("JUL", "22").
    static func dateBadge(startAt: Date, zone: TimeZone) -> (month: String, day: String) {
        let month = formatter("MMM", zone: zone).string(from: startAt).uppercased()
        let day = formatter("d", zone: zone).string(from: startAt)
        return (month, day)
    }

    static func startDateTime(startAt: Date, zone: TimeZone) -> String {
        formatter("EEE, MMM d 'at' h:mm a", zone: zone).string(from: startAt)
    }

    /// "Ends in 45m" / "Ends in 6h" / "Ends Jul 30" / "Expired" — expiration
    /// urgency text for the Special card.
    static func expirationLabel(expiresAt: Date, now: Date, zone: TimeZone) -> String {
        let remaining = expiresAt.timeIntervalSince(now)
        if remaining <= 0 { return "Expired" }
        let hours = remaining / 3600.0
        if hours < 1 {
            let minutes = max(1, Int(remaining / 60.0))
            return "Ends in \(minutes)m"
        }
        if hours < 24 {
            return "Ends in \(Int(hours))h"
        }
        return "Ends \(formatter("MMM d", zone: zone).string(from: expiresAt))"
    }
}
