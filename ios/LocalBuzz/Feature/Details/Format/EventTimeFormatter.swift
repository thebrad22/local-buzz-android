import Foundation

/// Full Event-detail date/time text — distinct from `HomeDateTimeFormatter`
/// (card-only, single line). Always resolves in the event's own `TimeZone`
/// (never silently converts to the viewer's), built on `Calendar`/
/// `DateFormatter` so DST transitions and overnight spans fall out of plain
/// date math. Mirrors Android's `EventTimeFormatter`.
enum EventTimeFormatter {
    struct EventTimeDisplay: Equatable {
        let startDateText: String
        let startTimeText: String
        let endTimeText: String?
        /// Only non-nil when `endAt` falls on a different calendar date than
        /// `startAt` in the event's own zone — never shown redundantly.
        let endDateText: String?
        /// Short zone abbreviation at the event's own instant (DST-correct).
        let timezoneLabel: String
        let isViewerInDifferentZone: Bool
        /// Only present when `isViewerInDifferentZone`.
        let viewerZoneNote: String?
    }

    /// `eventTimezoneId` is the event's own recorded IANA zone; falls back to
    /// `viewerZone` when missing/unparseable rather than failing.
    static func format(
        startAt: Date,
        endAt: Date?,
        eventTimezoneId: String?,
        viewerZone: TimeZone = .current,
        locale: Locale = .current
    ) -> EventTimeDisplay {
        let eventZone = eventTimezoneId.flatMap { TimeZone(identifier: $0) } ?? viewerZone

        func formatter(_ pattern: String, zone: TimeZone) -> DateFormatter {
            let f = DateFormatter()
            f.locale = locale
            f.timeZone = zone
            f.dateFormat = pattern
            return f
        }

        let dateFormatter = formatter("EEEE, MMMM d, yyyy", zone: eventZone)
        let timeFormatter = formatter("h:mm a", zone: eventZone)
        let zoneAbbrFormatter = formatter("zzz", zone: eventZone)

        var eventCalendar = Calendar(identifier: .gregorian)
        eventCalendar.timeZone = eventZone
        let endDateText: String? = endAt.flatMap { end in
            eventCalendar.isDate(end, inSameDayAs: startAt) ? nil : dateFormatter.string(from: end)
        }

        let differsFromViewer = viewerZone.secondsFromGMT(for: startAt) != eventZone.secondsFromGMT(for: startAt)
        let viewerNote: String? = differsFromViewer
            ? "Your local time: \(formatter("h:mm a", zone: viewerZone).string(from: startAt)) \(formatter("zzz", zone: viewerZone).string(from: startAt))"
            : nil

        return EventTimeDisplay(
            startDateText: dateFormatter.string(from: startAt),
            startTimeText: timeFormatter.string(from: startAt),
            endTimeText: endAt.map { timeFormatter.string(from: $0) },
            endDateText: endDateText,
            timezoneLabel: zoneAbbrFormatter.string(from: startAt),
            isViewerInDifferentZone: differsFromViewer,
            viewerZoneNote: viewerNote
        )
    }
}
