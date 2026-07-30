import Foundation

/// A calendar date with no time-of-day or timezone attached — mirrors
/// Android's `java.time.LocalDate`, used for `Trip.startDate`/`endDate` and
/// `TripItem.date` per `DATA_MODEL.md`'s "a trip day is a calendar concept,
/// not an instant" convention. Backed by year/month/day only; all arithmetic
/// runs through a fixed UTC Gregorian calendar internally so day math never
/// shifts across a DST boundary the way a real `Date`/local-`TimeZone`
/// computation could — matching `LocalDate`'s own zone-agnostic guarantee.
struct CalendarDate: Comparable, Hashable {
    let year: Int
    let month: Int
    let day: Int

    private static var utcCalendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }()

    init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    /// Parses an ISO `yyyy-MM-dd` string — the exact format `TripDto`/
    /// `TripItemDto` store. Traps on malformed input, matching Android's
    /// `LocalDate.parse` throwing behavior surfaced upstream as a mapper
    /// precondition (Firestore data written by this app's own mappers is
    /// always well-formed; a malformed value indicates data corruption, not
    /// a recoverable runtime state).
    init(isoString: String) {
        let parts = isoString.split(separator: "-")
        guard parts.count == 3, let y = Int(parts[0]), let m = Int(parts[1]), let d = Int(parts[2]) else {
            preconditionFailure("Invalid ISO date: \(isoString)")
        }
        self.init(year: y, month: m, day: d)
    }

    /// Extracts the calendar date of `date` as observed in `zone`.
    static func from(date: Date, zone: TimeZone) -> CalendarDate {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let components = calendar.dateComponents([.year, .month, .day], from: date)
        return CalendarDate(year: components.year!, month: components.month!, day: components.day!)
    }

    var isoString: String { String(format: "%04d-%02d-%02d", year, month, day) }

    /// A `Date` at UTC midnight representing this calendar date — for
    /// `DateFormatter`-based display text only (paired with a UTC-timeZone
    /// formatter so the displayed day never shifts). Never use this for
    /// storage or equality/ordering — `isoString`/`Comparable` already cover
    /// those without going through `Date` at all.
    var asUTCDate: Date {
        Self.utcCalendar.date(from: DateComponents(year: year, month: month, day: day))!
    }

    func adding(days: Int) -> CalendarDate {
        let shifted = Self.utcCalendar.date(byAdding: .day, value: days, to: asUTCDate)!
        return CalendarDate.from(date: shifted, zone: TimeZone(identifier: "UTC")!)
    }

    /// Whole days from `self` to `other` — mirrors `ChronoUnit.DAYS.between(self, other)`.
    func daysUntil(_ other: CalendarDate) -> Int {
        Self.utcCalendar.dateComponents([.day], from: asUTCDate, to: other.asUTCDate).day ?? 0
    }

    static func < (lhs: CalendarDate, rhs: CalendarDate) -> Bool {
        (lhs.year, lhs.month, lhs.day) < (rhs.year, rhs.month, rhs.day)
    }
}
