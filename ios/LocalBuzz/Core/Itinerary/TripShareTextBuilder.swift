import Foundation

/// Plain-text formatting for the iOS share sheet (`ExternalIntents`-style
/// share action). Never includes a private Firestore path or document ID —
/// only human-readable trip/day/item content, matching the "no private
/// Firestore paths in shared text" requirement. Mirrors Android's
/// `TripShareTextBuilder`.
enum TripShareTextBuilder {
    static func buildTripShareText(trip: Trip, days: [DayGrouper.Day]) -> String {
        var lines: [String] = [trip.name]
        if let destination = trip.destinationLabel, !destination.trimmingCharacters(in: .whitespaces).isEmpty {
            lines.append(destination)
        }
        lines.append(dateRangeLabel(trip: trip))
        for day in days {
            guard !day.items.isEmpty else { continue }
            lines.append("")
            lines.append(dayFormatter.string(from: day.date.asUTCDate))
            for item in day.items {
                lines.append("  \(itemLine(item))")
            }
        }
        return lines.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func buildItemShareText(trip: Trip, item: TripItem) -> String {
        var lines: [String] = [item.title, "From: \(trip.name)"]
        if let date = item.date {
            let timeSuffix = item.startTime.map { " at \($0)" } ?? ""
            lines.append("\(dayFormatter.string(from: date.asUTCDate))\(timeSuffix)")
        }
        if let venue = item.venueName, !venue.trimmingCharacters(in: .whitespaces).isEmpty {
            lines.append(venue)
        }
        if let notes = item.notes, !notes.trimmingCharacters(in: .whitespaces).isEmpty {
            lines.append(notes)
        }
        return lines.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// Exposed for previews/tests that want a locale-correct weekday label without the full builder.
    static func weekdayLabel(_ date: CalendarDate) -> String {
        weekdayFormatter.string(from: date.asUTCDate)
    }

    private static func itemLine(_ item: TripItem) -> String {
        let time = item.startTime ?? "Time TBD"
        let venue = item.venueName.map { " @ \($0)" } ?? ""
        return "\(time) — \(item.title)\(venue)"
    }

    private static func dateRangeLabel(trip: Trip) -> String {
        let sameMonth = trip.startDate.month == trip.endDate.month && trip.startDate.year == trip.endDate.year
        let startLabel = monthDayFormatter.string(from: trip.startDate.asUTCDate)
        let endLabel = sameMonth ? "\(trip.endDate.day)" : monthDayFormatter.string(from: trip.endDate.asUTCDate)
        return "\(startLabel)–\(endLabel), \(trip.endDate.year)"
    }

    private static var dayFormatter: DateFormatter { makeFormatter("EEEE, MMM d") }
    private static var monthDayFormatter: DateFormatter { makeFormatter("MMM d") }
    private static var weekdayFormatter: DateFormatter { makeFormatter("EEEE") }

    private static func makeFormatter(_ pattern: String) -> DateFormatter {
        let formatter = DateFormatter()
        formatter.dateFormat = pattern
        formatter.timeZone = TimeZone(identifier: "UTC")
        formatter.locale = Locale.current
        return formatter
    }
}
