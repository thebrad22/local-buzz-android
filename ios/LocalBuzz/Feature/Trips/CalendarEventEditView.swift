import EventKit
import EventKitUI
import SwiftUI

/// `UIViewControllerRepresentable` wrapper around `EKEventEditViewController`
/// — the presentation Chunk 9a's `ItineraryCalendarFields` doc comment left
/// to this UI chunk. Mirrors the intent of Android's
/// `ItineraryCalendarIntent.launchAddToCalendar`'s `ACTION_INSERT`: the user
/// always sees the system's own editable event screen and must explicitly
/// tap "Add" — this never silently writes a calendar entry itself. Requires
/// an `NSCalendarsWriteOnlyAccessUsageDescription` (iOS 17+) or
/// `NSCalendarsUsageDescription` (earlier) entry in `Info.plist`, which
/// hasn't been added yet — same "App-level Info.plist edits are outside a
/// feature chunk's file ownership" situation as Chunk 6's Google Maps API
/// key (see `IOS_BUILD_PLAN.md`'s Known Issues for this chunk). Without that
/// entry, `EKEventEditViewController` fails to present and this view's
/// `onCancel` fires immediately.
struct CalendarEventEditView: UIViewControllerRepresentable {
    let fields: CalendarIntentFields
    let onFinished: () -> Void

    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let controller = EKEventEditViewController()
        let store = EKEventStore()
        controller.eventStore = store
        let event = EKEvent(eventStore: store)
        event.title = fields.title
        event.startDate = fields.startDate
        event.endDate = fields.endDate
        event.timeZone = TimeZone(identifier: fields.timeZoneIdentifier)
        event.location = fields.location
        event.notes = fields.description
        controller.event = event
        controller.editViewDelegate = context.coordinator
        return controller
    }

    func updateUIViewController(_ uiViewController: EKEventEditViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator(onFinished: onFinished) }

    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let onFinished: () -> Void

        init(onFinished: @escaping () -> Void) {
            self.onFinished = onFinished
        }

        func eventEditViewController(_ controller: EKEventEditViewController, didCompleteWith action: EKEventEditViewAction) {
            onFinished()
        }
    }
}
