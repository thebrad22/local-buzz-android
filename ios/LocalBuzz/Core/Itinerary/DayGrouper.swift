import Foundation

/// Groups a trip's items into one bucket per calendar day of the trip
/// (`Trip.startDate`...`Trip.endDate` inclusive), plus a separate
/// unscheduled bucket for items with no `TripItem.date` yet. `TripItem.date`
/// is already a timezone-agnostic `CalendarDate` (`DATA_MODEL.md` §3 — "a
/// trip day is a calendar concept, not an instant"), so grouping itself is a
/// plain dictionary bucket; the timezone-aware part of this system is
/// upstream, at the point an `Event`'s `startAt`/`endAt` `Date` is converted
/// into a `CalendarDate`/time-of-day pair using the event's own zone (see
/// the "Add LocalBuzz event" flow) before it ever reaches a `TripItem`.
/// Mirrors Android's `DayGrouper`.
enum DayGrouper {
    struct Day {
        let date: CalendarDate
        let items: [TripItem]
    }

    /// Stable within-day ordering: earliest start time first (items with no
    /// time sort last), ties broken by `TripItem.sortOrder`.
    static func withinDayOrder(_ lhs: TripItem, _ rhs: TripItem) -> Bool {
        let lhsTime = lhs.startTime ?? "24:00"
        let rhsTime = rhs.startTime ?? "24:00"
        if lhsTime != rhsTime { return lhsTime < rhsTime }
        return lhs.sortOrder < rhs.sortOrder
    }

    static func groupByDay(trip: Trip, items: [TripItem]) -> [Day] {
        var byDate: [CalendarDate: [TripItem]] = [:]
        for item in items {
            guard let date = item.date else { continue }
            byDate[date, default: []].append(item)
        }
        var days: [Day] = []
        var cursor = trip.startDate
        while cursor <= trip.endDate {
            let dayItems = (byDate[cursor] ?? []).sorted(by: withinDayOrder)
            days.append(Day(date: cursor, items: dayItems))
            cursor = cursor.adding(days: 1)
        }
        return days
    }

    static func unscheduledItems(_ items: [TripItem]) -> [TripItem] {
        items.filter { $0.date == nil }.sorted { $0.sortOrder < $1.sortOrder }
    }
}
