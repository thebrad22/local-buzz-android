import Foundation

/// The exact "Closes at 8:00 PM" / "Opens at 9:00 AM" / "Opens Tue at 9:00 AM"
/// / "Hours unavailable" text (`APP_SPEC.md`), layered on top of
/// `BusinessHoursCalculator.currentState` (which only resolves the coarse
/// open/closed state) to also find the *next transition time*. Missing hours
/// never resolve to "Closed" — only "Hours unavailable". Mirrors Android's
/// `BusinessOpenStatusFormatter`.
enum BusinessOpenStatusFormatter {
    private static let weekdayKeys = BusinessHours.weekdays

    static func statusText(hours: BusinessHours?, now: Date, locale: Locale = .current) -> String {
        let state = BusinessHoursCalculator.currentState(hours, now: now)
        guard let hours, state != .hoursUnavailable,
              let zone = TimeZone(identifier: hours.timezone) else { return "Hours unavailable" }

        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let weekday = calendar.component(.weekday, from: now) // 1 = Sunday
        let todayIndex = (weekday - 1 + 6) % 7 // Monday-first
        let parts = calendar.dateComponents([.hour, .minute], from: now)
        let nowMinutes = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)

        switch state {
        case .open:
            if let closes = closingMinutesToday(hours, dayIndex: todayIndex, nowMinutes: nowMinutes) {
                return "Closes at \(timeText(closes, locale: locale))"
            }
            return "Open"
        case .closed:
            return nextOpenLabel(hours, todayIndex: todayIndex, nowMinutes: nowMinutes, locale: locale)
        case .hoursUnavailable:
            return "Hours unavailable"
        }
    }

    /// `"HH:mm"` → minutes since midnight, nil when unparseable.
    static func minutes(_ time: String) -> Int? {
        let parts = time.split(separator: ":")
        guard parts.count >= 2, let h = Int(parts[0]), let m = Int(parts[1]) else { return nil }
        return h * 60 + m
    }

    private static func closingMinutesToday(_ hours: BusinessHours, dayIndex: Int, nowMinutes: Int) -> Int? {
        guard let dayHours = hours.weekly[weekdayKeys[dayIndex]] else { return nil }
        for interval in dayHours.intervals {
            guard let opens = minutes(interval.opensAt), let closes = minutes(interval.closesAt) else { continue }
            let isOpenNow = closes <= opens
                ? (nowMinutes >= opens || nowMinutes < closes)
                : (nowMinutes >= opens && nowMinutes <= closes)
            if isOpenNow { return closes }
        }
        return nil
    }

    private static func nextOpenLabel(_ hours: BusinessHours, todayIndex: Int, nowMinutes: Int, locale: Locale) -> String {
        for offset in 0...7 {
            let dayIndex = (todayIndex + offset) % 7
            guard let dayHours = hours.weekly[weekdayKeys[dayIndex]], !dayHours.closed else { continue }
            let nextOpen = dayHours.intervals
                .compactMap { minutes($0.opensAt) }
                .filter { offset > 0 || $0 > nowMinutes }
                .min()
            guard let nextOpen else { continue }
            if offset == 0 { return "Opens at \(timeText(nextOpen, locale: locale))" }
            return "Opens \(shortDayLabel(dayIndex, locale: locale)) at \(timeText(nextOpen, locale: locale))"
        }
        return "Closed"
    }

    static func timeText(_ minutesSinceMidnight: Int, locale: Locale) -> String {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let date = utc.date(from: DateComponents(
            year: 2000, month: 1, day: 1, hour: (minutesSinceMidnight / 60) % 24, minute: minutesSinceMidnight % 60
        )) ?? Date(timeIntervalSince1970: 0)
        let f = DateFormatter()
        f.locale = locale
        f.timeZone = utc.timeZone
        f.dateFormat = "h:mm a"
        return f.string(from: date)
    }

    private static func shortDayLabel(_ mondayFirstIndex: Int, locale: Locale) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.locale = locale
        return calendar.shortWeekdaySymbols[(mondayFirstIndex + 1) % 7]
    }
}

/// Hours-section display row, one per day.
struct WeeklyHoursRow {
    let dayLabel: String
    let isToday: Bool
    let dayHours: DayHours
}

extension BusinessHours {
    /// `todayIndex` is Monday-first (0 = Monday).
    func toWeeklyRows(todayIndex: Int, locale: Locale = .current) -> [WeeklyHoursRow] {
        var calendar = Calendar(identifier: .gregorian)
        calendar.locale = locale
        return BusinessHours.weekdays.enumerated().map { index, key in
            WeeklyHoursRow(
                dayLabel: calendar.weekdaySymbols[(index + 1) % 7],
                isToday: index == todayIndex,
                dayHours: weekly[key] ?? DayHours(closed: true)
            )
        }
    }

    /// Monday-first weekday index of `date` in this schedule's own timezone.
    func todayIndex(now: Date) -> Int {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: timezone) ?? .current
        return (calendar.component(.weekday, from: now) - 1 + 6) % 7
    }
}
