import Foundation

/// Special-detail expiration urgency text — calendar-day-relative ("Ends
/// today"/"Ends tomorrow"/"N days remaining"), deliberately not a live
/// ticking countdown (`APP_SPEC.md`). Distinct wording from
/// `HomeDateTimeFormatter.expirationLabel`. Mirrors Android's
/// `SpecialExpirationFormatter`.
enum SpecialExpirationFormatter {
    static func format(expiresAt: Date, now: Date, zone: TimeZone) -> String {
        guard expiresAt > now else { return "Expired" }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let today = calendar.startOfDay(for: now)
        let expiryDay = calendar.startOfDay(for: expiresAt)
        let daysUntil = calendar.dateComponents([.day], from: today, to: expiryDay).day ?? 0
        switch daysUntil {
        case 0: return "Ends today"
        case 1: return "Ends tomorrow"
        default: return "\(daysUntil) days remaining"
        }
    }
}
