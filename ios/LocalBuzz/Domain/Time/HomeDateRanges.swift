import Foundation

/// Pure date/timezone math for Home's "Happening Soon" and "This Weekend"
/// sections (`HOME_FEED.md`). Every function takes an explicit `now`/`TimeZone`
/// rather than reading the system clock/device timezone directly, so tests
/// can pin "now" and any timezone. Mirrors Android's `domain.time.HomeDateRanges`
/// — kept as its own type rather than reusing `ExploreDateRanges` (Chunk 6)
/// because Home's "This Weekend" (Friday 17:00 through Sunday 23:59:59, a
/// rolling window that stays on the *current* weekend once it's started) is a
/// deliberately different definition from Explore's plain Saturday–Sunday
/// date filter — the two features answer different questions ("what's
/// happening this weekend" vs. "filter to weekend dates") and Android itself
/// keeps them as separate types.
///
/// Uses `Calendar`/`Date` exclusively (`Calendar.startOfDay(for:)`,
/// `date(bySettingHour:minute:second:of:)`), which resolves daylight-saving
/// gaps/overlaps correctly on its own — no manual hour/second arithmetic that
/// could drift across a DST transition.
enum HomeDateRanges {

    /// [00:00:00, 23:59:59.999] of "today" in `zone`, per `now`.
    static func todayRange(now: Date, zone: TimeZone) -> ClosedRange<Date> {
        dayRange(for: now, zone: zone)
    }

    /// [start-of-today, end-of-day 4 days from now] in `zone`, per `now` — a
    /// rolling 5-day window (today plus the next 4 days), used by Home's
    /// "Happening soon" section.
    static func next5DaysRange(now: Date, zone: TimeZone) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let startOfToday = calendar.startOfDay(for: now)
        let plus5Days = calendar.date(byAdding: .day, value: 5, to: startOfToday) ?? startOfToday
        let end = plus5Days.addingTimeInterval(-0.001)
        return startOfToday...end
    }

    /// "This weekend" = Friday 17:00 through Sunday 23:59:59 in `zone`. If
    /// `now` falls on a Saturday or Sunday, this returns the *current*
    /// weekend (the Friday that already passed), not next week's —
    /// otherwise it returns the upcoming (or today, if today is Friday)
    /// weekend. Documented definition, `HOME_FEED.md`.
    static func weekendRange(now: Date, zone: TimeZone) -> ClosedRange<Date> {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let today = calendar.startOfDay(for: now)
        // Calendar weekday: 1 = Sunday ... 6 = Friday, 7 = Saturday.
        let weekday = calendar.component(.weekday, from: today)
        let friday: Date
        switch weekday {
        case 7: // Saturday
            friday = calendar.date(byAdding: .day, value: -1, to: today) ?? today
        case 1: // Sunday
            friday = calendar.date(byAdding: .day, value: -2, to: today) ?? today
        default:
            let daysUntilFriday = (6 - weekday + 7) % 7
            friday = calendar.date(byAdding: .day, value: daysUntilFriday, to: today) ?? today
        }
        let start = calendar.date(bySettingHour: 17, minute: 0, second: 0, of: friday) ?? friday
        let sunday = calendar.date(byAdding: .day, value: 2, to: friday) ?? friday
        let end = calendar.date(bySettingHour: 23, minute: 59, second: 59, of: sunday) ?? sunday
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

    /// The effective end instant for an event whose `endAt` is missing — the
    /// domain model has no explicit "all-day" flag, so a missing end time is
    /// treated as lasting through the end of its own local start day. A
    /// documented simplification (`HOME_FEED.md`), not a claim the event is
    /// actually still happening at 11:59 PM.
    static func effectiveEndInstant(startAt: Date, endAt: Date?, zone: TimeZone) -> Date {
        if let endAt { return endAt }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let startOfStartDay = calendar.startOfDay(for: startAt)
        let nextDay = calendar.date(byAdding: .day, value: 1, to: startOfStartDay) ?? startOfStartDay
        return nextDay.addingTimeInterval(-0.001)
    }

    /// True if `[startAt, effectiveEnd]` overlaps `[rangeStart, rangeEnd]` at
    /// all — a plain interval-overlap check, which correctly handles every
    /// case the spec calls out (overnight events crossing midnight,
    /// multi-day events, a missing end time) without special-casing any of
    /// them individually.
    static func overlaps(startAt: Date, endAt: Date?, zone: TimeZone, rangeStart: Date, rangeEnd: Date) -> Bool {
        let effectiveEnd = effectiveEndInstant(startAt: startAt, endAt: endAt, zone: zone)
        return startAt <= rangeEnd && effectiveEnd >= rangeStart
    }

    /// The event's own timezone if present and valid, else `fallbackZone`
    /// (the active discovery location's timezone) — never the bare device
    /// timezone (`APP_SPEC.md`: "do not compare dates only using the device
    /// timezone").
    static func zoneForEvent(eventTimezone: String?, fallbackZone: TimeZone) -> TimeZone {
        eventTimezone.flatMap(TimeZone.init(identifier:)) ?? fallbackZone
    }
}
