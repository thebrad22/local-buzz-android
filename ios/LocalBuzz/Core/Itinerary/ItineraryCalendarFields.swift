import Foundation

/// Pure, EventKit-free computation of what a calendar entry for a
/// `TripItem` should contain — split out from the actual EventKit
/// presentation (a SwiftUI-layer concern, `EKEventEditViewController`
/// wrapped as a `UIViewControllerRepresentable`, left to Trips' UI chunk) so
/// it's directly unit-testable without EventKit permissions or a Simulator.
/// Mirrors Android's `CalendarIntentFields`.
struct CalendarIntentFields: Identifiable {
    let title: String
    let startDate: Date
    let endDate: Date
    let timeZoneIdentifier: String
    let location: String?
    let description: String?

    /// `Identifiable` added in Chunk 9b (Trips UI) so this can back a
    /// `.sheet(item:)` presentation of `CalendarEventEditView` — no
    /// meaningful identity beyond "which calendar entry is currently being
    /// presented," so title+start-time is a sufficient key.
    var id: String { "\(title)_\(startDate.timeIntervalSince1970)" }
}

/// Generic per-itinerary-item calendar field computation, mirroring
/// Android's `ItineraryCalendarIntent`'s safety invariants: never requests
/// calendar write access itself (that's the presenting view's job via
/// `EKEventEditViewController`, which always requires an explicit user tap
/// to save — the closest iOS equivalent of Android's `ACTION_INSERT` never
/// silently writing), a missing end time defaults to a documented 2-hour
/// duration, and a missing `TripItem.date` simply means no calendar action
/// is offered (checked by the caller via `canAddToCalendar`).
enum ItineraryCalendarFields {
    private static let defaultDurationSeconds: TimeInterval = 2 * 60 * 60
    private static let defaultStartHour = 9

    static func canAddToCalendar(_ item: TripItem) -> Bool { item.date != nil }

    /// Returns `nil` when `item` has no date (see `canAddToCalendar`).
    /// A missing/invalid start time falls back to a documented 9:00 AM.
    static func buildFields(item: TripItem, fallbackTimezone: String?) -> CalendarIntentFields? {
        guard let date = item.date else { return nil }
        let timeZone = TimeZone(identifier: item.timezone ?? fallbackTimezone ?? "") ?? TimeZone.current
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone

        let startComponents = parseTimeComponents(item.startTime) ?? DateComponents(hour: defaultStartHour, minute: 0)
        var startDateComponents = DateComponents(year: date.year, month: date.month, day: date.day)
        startDateComponents.hour = startComponents.hour
        startDateComponents.minute = startComponents.minute
        guard let startDate = calendar.date(from: startDateComponents) else { return nil }

        let endDate: Date
        if let endComponents = parseTimeComponents(item.endTime) {
            var endDateComponents = DateComponents(year: date.year, month: date.month, day: date.day)
            endDateComponents.hour = endComponents.hour
            endDateComponents.minute = endComponents.minute
            endDate = calendar.date(from: endDateComponents) ?? startDate.addingTimeInterval(defaultDurationSeconds)
        } else {
            endDate = startDate.addingTimeInterval(defaultDurationSeconds)
        }

        let location = [item.venueName, item.address?.line1, item.address?.city]
            .compactMap { $0 }
            .filter { !$0.isEmpty }
            .joined(separator: ", ")

        let description = item.notes.map { String($0.prefix(500)) }
        return CalendarIntentFields(
            title: item.title,
            startDate: startDate,
            endDate: endDate,
            timeZoneIdentifier: timeZone.identifier,
            location: location.isEmpty ? nil : location,
            description: (description?.isEmpty ?? true) ? nil : description
        )
    }

    private static func parseTimeComponents(_ value: String?) -> DateComponents? {
        guard let value else { return nil }
        let parts = value.split(separator: ":")
        guard parts.count == 2, let hour = Int(parts[0]), let minute = Int(parts[1]) else { return nil }
        return DateComponents(hour: hour, minute: minute)
    }
}
