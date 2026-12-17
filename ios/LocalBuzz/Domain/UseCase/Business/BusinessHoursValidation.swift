import Foundation

/// Pure validation + editing helpers for the registration/edit "Hours" step.
/// Supports closed days, multiple intervals per day and overnight intervals.
/// Overlap detection is same-day only (documented simplification, as on
/// Android). Mirrors Android's `BusinessHoursValidation`.
enum BusinessHoursValidation {
    private static let minutesPerDay = 24 * 60

    /// `nil` for a well-formed `HH:mm` string, an error message otherwise.
    static func validateTimeFormat(_ time: String) -> String? {
        time.range(of: "^([01]\\d|2[0-3]):[0-5]\\d$", options: .regularExpression) != nil
            ? nil : "Use 24-hour HH:mm format (e.g. 09:00)."
    }

    private static func minutesOf(_ time: String) -> Int {
        let parts = time.split(separator: ":").compactMap { Int($0) }
        return parts[0] * 60 + parts[1]
    }

    /// Half-open `[open, close)` minute range; an overnight interval extends by 24h.
    private static func minuteRange(_ interval: OpeningInterval) -> Range<Int> {
        let open = minutesOf(interval.opensAt)
        let closeRaw = minutesOf(interval.closesAt)
        let close = closeRaw <= open ? closeRaw + minutesPerDay : closeRaw
        return open..<close
    }

    static func validateDay(_ day: DayHours) -> [String] {
        if day.closed { return [] }
        if day.intervals.isEmpty { return ["Add at least one interval, or mark this day closed."] }

        var errors: [String] = []
        for interval in day.intervals {
            if let e = validateTimeFormat(interval.opensAt) { errors.append(e) }
            if let e = validateTimeFormat(interval.closesAt) { errors.append(e) }
            if interval.opensAt == interval.closesAt { errors.append("Opening and closing time cannot be the same.") }
        }
        if !errors.isEmpty { return errors }

        let ranges = day.intervals.map(minuteRange)
        for i in ranges.indices {
            for j in (i + 1)..<max(ranges.count, i + 1) where ranges[i].overlaps(ranges[j]) {
                errors.append(
                    "Intervals \(day.intervals[i].opensAt)–\(day.intervals[i].closesAt) and " +
                    "\(day.intervals[j].opensAt)–\(day.intervals[j].closesAt) overlap."
                )
            }
        }
        return errors
    }

    /// Every weekday's errors, keyed by weekday name; days with no errors are omitted.
    static func validate(_ hours: BusinessHours) -> [String: [String]] {
        var result: [String: [String]] = [:]
        for day in BusinessHours.weekdays {
            guard let dayHours = hours.weekly[day] else { continue }
            let errors = validateDay(dayHours)
            if !errors.isEmpty { result[day] = errors }
        }
        return result
    }

    /// Flattened in weekday order (Android's `values.flatten()` over an insertion-ordered map).
    static func validationMessages(_ hours: BusinessHours) -> [String] {
        let byDay = validate(hours)
        return BusinessHours.weekdays.flatMap { byDay[$0] ?? [] }
    }

    static func isValid(_ hours: BusinessHours) -> Bool { validate(hours).isEmpty }

    /// A new weekly map with `source`'s hours copied onto every day in `targetDays`.
    static func copyToOtherDays(_ weekly: [String: DayHours], source: String, targetDays: [String]) -> [String: DayHours] {
        guard let sourceHours = weekly[source] else { return weekly }
        var copy = weekly
        for day in targetDays { copy[day] = sourceHours }
        return copy
    }

    /// A default all-closed week.
    static func emptyWeek() -> [String: DayHours] {
        Dictionary(uniqueKeysWithValues: BusinessHours.weekdays.map { ($0, DayHours(closed: true)) })
    }
}
