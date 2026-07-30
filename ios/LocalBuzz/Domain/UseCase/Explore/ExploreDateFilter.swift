import Foundation

/// Any/Today/Tomorrow/This weekend/Custom range. Mirrors Android's
/// `domain.usecase.explore.ExploreDateFilter`.
enum ExploreDateFilter: Equatable {
    case any
    case today
    case tomorrow
    case weekend
    case customRange(startDate: DateComponents, endDate: DateComponents)
}

/// Adds "Tomorrow" and an arbitrary custom-date-range boundary to
/// `HomeDateRanges`-equivalent math. `HomeDateRanges` itself hasn't been
/// ported yet (Chunk 5's territory) — this chunk implements the DST-safe
/// day-range math directly rather than blocking on that port, since it's a
/// small, self-contained calculation. A future Chunk 5 session porting
/// `domain.time.HomeDateRanges` should reconcile/reuse this if it needs the
/// identical Today/Weekend logic.
enum ExploreDateRanges {
    static func todayRange(now: Date, zone: TimeZone) -> ClosedRange<Date> {
        dayRange(for: now, zone: zone)
    }

    static func tomorrowRange(now: Date, zone: TimeZone) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: now) ?? now
        return dayRange(for: tomorrow, zone: zone)
    }

    /// Saturday–Sunday of the current week, in `zone`.
    static func weekendRange(now: Date, zone: TimeZone) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let weekday = calendar.component(.weekday, from: now) // 1 = Sunday ... 7 = Saturday
        let daysUntilSaturday = (7 - weekday) % 7
        let saturday = calendar.date(byAdding: .day, value: daysUntilSaturday, to: now) ?? now
        let sunday = calendar.date(byAdding: .day, value: 1, to: saturday) ?? saturday
        let start = dayRange(for: saturday, zone: zone).lowerBound
        let end = dayRange(for: sunday, zone: zone).upperBound
        return start...end
    }

    static func customRange(startDate: DateComponents, endDate: DateComponents, zone: TimeZone) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let start = calendar.date(from: startDate) ?? Date()
        let endDay = calendar.date(from: endDate) ?? start
        let endExclusive = calendar.date(byAdding: .day, value: 1, to: endDay) ?? endDay
        let end = endExclusive.addingTimeInterval(-0.001)
        return start...end
    }

    private static func dayRange(for date: Date, zone: TimeZone) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let start = calendar.startOfDay(for: date)
        let nextDay = calendar.date(byAdding: .day, value: 1, to: start) ?? start
        let end = nextDay.addingTimeInterval(-0.001)
        return start...end
    }

    /// True if `[startAt, endAt ?? startAt]` overlaps `[rangeStart, rangeEnd]`.
    static func overlaps(startAt: Date, endAt: Date?, rangeStart: Date, rangeEnd: Date) -> Bool {
        let effectiveEnd = endAt ?? startAt
        return startAt <= rangeEnd && effectiveEnd >= rangeStart
    }
}
