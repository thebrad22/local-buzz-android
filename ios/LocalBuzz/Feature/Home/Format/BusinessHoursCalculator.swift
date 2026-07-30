import Foundation

enum BusinessOpenState { case open, closed, hoursUnavailable }

/// Approximate open/closed state for the Business card — always resolved in
/// the business's *own* timezone (`BusinessHours.timezone`), never the
/// device's. Any missing/malformed piece of data resolves to
/// `.hoursUnavailable` rather than assuming closed. Mirrors Android's
/// `feature.home.format.BusinessHoursCalculator`.
enum BusinessHoursCalculator {
    static func currentState(_ hours: BusinessHours?, now: Date) -> BusinessOpenState {
        guard let hours, let zone = TimeZone(identifier: hours.timezone) else { return .hoursUnavailable }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let weekday = calendar.component(.weekday, from: now)
        let todayKey = Self.weekdayKeys[(weekday - 1 + 6) % 7] // Calendar's .weekday is 1=Sunday; keys are Monday-first.

        let dateFormatter = DateFormatter()
        dateFormatter.timeZone = zone
        dateFormatter.dateFormat = "yyyy-MM-dd"
        let dateKey = dateFormatter.string(from: now)

        let dayHours: DayHours
        if let override = hours.specialHours.first(where: { $0.date == dateKey }) {
            dayHours = DayHours(closed: override.closed, intervals: override.intervals)
        } else if let scheduled = hours.weekly[todayKey] {
            dayHours = scheduled
        } else {
            return .hoursUnavailable
        }

        if dayHours.closed { return .closed }
        if dayHours.intervals.isEmpty { return .hoursUnavailable }

        let nowComponents = calendar.dateComponents([.hour, .minute], from: now)
        guard let nowMinutes = nowComponents.hour.map({ $0 * 60 + (nowComponents.minute ?? 0) }) else {
            return .hoursUnavailable
        }

        var sawParsableInterval = false
        let isOpen = dayHours.intervals.contains { interval in
            guard let opens = Self.minutesSinceMidnight(interval.opensAt),
                  let closes = Self.minutesSinceMidnight(interval.closesAt) else { return false }
            sawParsableInterval = true
            if closes <= opens {
                // Overnight interval (e.g. 18:00-02:00).
                return nowMinutes >= opens || nowMinutes < closes
            }
            return nowMinutes >= opens && nowMinutes < closes
        }
        if !sawParsableInterval { return .hoursUnavailable }
        return isOpen ? .open : .closed
    }

    private static let weekdayKeys = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]

    private static func minutesSinceMidnight(_ time: String) -> Int? {
        let parts = time.split(separator: ":")
        guard parts.count == 2, let hour = Int(parts[0]), let minute = Int(parts[1]) else { return nil }
        return hour * 60 + minute
    }
}
