import Foundation

/// Mirrors Android's `TripConflictType`.
enum TripConflictType: Equatable {
    case timeOverlap
    case impossibleSameTime
    case endBeforeStart
    case outsideTripDates
    case duplicateEvent
    case missingTime
}

/// Mirrors Android's `TripConflictSeverity`.
enum TripConflictSeverity: Equatable {
    /// Cannot be resolved by reordering alone (e.g. two fixed items collide) — the user must edit one of the items.
    case blocking
    /// Resolvable — e.g. two flexible items overlap and reordering/optimization could fix it.
    case warning
    /// Not a problem, just missing information (e.g. no start time set yet).
    case info
}

struct TripConflict {
    let type: TripConflictType
    let severity: TripConflictSeverity
    let itemIds: [String]
    let message: String
}

/// Pure, deterministic conflict detection over a trip's items — no network,
/// no wall-clock dependency (every check compares items/dates to each other
/// or to the trip's own date range, never to "now"), so this is directly
/// unit-testable with plain fixtures. Mirrors Android's `ConflictDetector`.
enum ConflictDetector {
    static func detectConflicts(trip: Trip, items: [TripItem]) -> [TripConflict] {
        var conflicts: [TripConflict] = []
        conflicts += detectOutsideTripDates(trip: trip, items: items)
        conflicts += detectEndBeforeStart(items: items)
        conflicts += detectMissingTime(items: items)
        conflicts += detectDuplicateEvents(items: items)
        conflicts += detectTimeOverlaps(trip: trip, items: items)
        return conflicts
    }

    private static func detectOutsideTripDates(trip: Trip, items: [TripItem]) -> [TripConflict] {
        items
            .filter { item in
                guard let date = item.date else { return false }
                return date < trip.startDate || date > trip.endDate
            }
            .map { item in
                TripConflict(
                    type: .outsideTripDates,
                    severity: .warning,
                    itemIds: [item.id],
                    message: "\"\(item.title)\" is scheduled on \(item.date!.isoString) — outside the trip's "
                        + "\(trip.startDate.isoString)–\(trip.endDate.isoString) range."
                )
            }
    }

    private static func detectEndBeforeStart(items: [TripItem]) -> [TripConflict] {
        items.compactMap { item -> TripConflict? in
            guard let start = item.startTime.flatMap(parseTimeMinutes), let end = item.endTime.flatMap(parseTimeMinutes) else {
                return nil
            }
            guard end <= start else { return nil }
            return TripConflict(
                type: .endBeforeStart,
                severity: .blocking,
                itemIds: [item.id],
                message: "\"\(item.title)\" ends at \(item.endTime!), which isn't after its start time \(item.startTime!)."
            )
        }
    }

    private static func detectMissingTime(items: [TripItem]) -> [TripConflict] {
        items
            .filter { $0.date != nil && $0.startTime == nil }
            .map { item in
                TripConflict(type: .missingTime, severity: .info, itemIds: [item.id], message: "\"\(item.title)\" has no start time yet.")
            }
    }

    private static func detectDuplicateEvents(items: [TripItem]) -> [TripConflict] {
        var byEventId: [String: [TripItem]] = [:]
        for item in items {
            guard let eventId = item.eventId else { continue }
            byEventId[eventId, default: []].append(item)
        }
        return byEventId.values
            .filter { $0.count > 1 }
            .map { group in
                TripConflict(
                    type: .duplicateEvent,
                    severity: .warning,
                    itemIds: group.map { $0.id },
                    message: "\"\(group[0].title)\" was added to this trip more than once."
                )
            }
    }

    private static func detectTimeOverlaps(trip: Trip, items: [TripItem]) -> [TripConflict] {
        var conflicts: [TripConflict] = []
        let days = DayGrouper.groupByDay(trip: trip, items: items)
        for day in days {
            let timed: [(item: TripItem, start: Int, end: Int)] = day.items.compactMap { item in
                guard let start = item.startTime.flatMap(parseTimeMinutes) else { return nil }
                let end = item.endTime.flatMap(parseTimeMinutes) ?? start
                return (item, start, end)
            }
            for i in timed.indices {
                for j in (i + 1)..<timed.count {
                    let a = timed[i]
                    let b = timed[j]
                    guard a.start < b.end && b.start < a.end else { continue }
                    let bothFixed = a.item.isFixed && b.item.isFixed
                    conflicts.append(
                        TripConflict(
                            type: bothFixed ? .impossibleSameTime : .timeOverlap,
                            severity: bothFixed ? .blocking : .warning,
                            itemIds: [a.item.id, b.item.id],
                            message: "\"\(a.item.title)\" and \"\(b.item.title)\" overlap on \(day.date.isoString)."
                        )
                    )
                }
            }
        }
        return conflicts
    }

    /// Parses an `"HH:mm"` string into minutes-since-midnight — the Swift
    /// stand-in for `java.time.LocalTime.parse`, which `TripItem.startTime`/
    /// `endTime` always store in.
    private static func parseTimeMinutes(_ value: String) -> Int? {
        let parts = value.split(separator: ":")
        guard parts.count == 2, let hour = Int(parts[0]), let minute = Int(parts[1]), (0...23).contains(hour), (0...59).contains(minute) else {
            return nil
        }
        return hour * 60 + minute
    }
}
