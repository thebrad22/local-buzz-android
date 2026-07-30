import EventKit
import Foundation
import UIKit

/// Safe external-action launchers (maps, dialer, browser, Sharesheet, add-
/// to-calendar) — the iOS counterpart to Android's `core.common.ExternalIntents`.
/// Never assumes a specific app is installed — falls back to a browser URL
/// for directions when Apple Maps' URL scheme is somehow unavailable — and
/// every launch is guarded so a missing handler never crashes the app.
enum ExternalIntents {
    /// No-op if neither `geo` nor `address` is available — callers should
    /// only surface a "Directions" action when one of the two exists.
    static func launchDirections(geo: GeoLocation?, address: Address?, label: String) {
        let query: String
        if let geo {
            query = "\(geo.latitude),\(geo.longitude)"
        } else if let address {
            query = addressLine(address)
        } else {
            return
        }
        guard !query.isEmpty,
              let encoded = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "https://maps.apple.com/?q=\(encoded)") else { return }
        UIApplication.shared.open(url)
    }

    @MainActor
    static func launchShare(text: String) {
        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
              let root = scene.windows.first?.rootViewController else { return }
        let activity = UIActivityViewController(activityItems: [text], applicationActivities: nil)
        root.present(activity, animated: true)
    }

    /// Opens the dialer pre-filled rather than placing the call directly —
    /// mirrors Android's `ACTION_DIAL` (not `ACTION_CALL`), so no runtime
    /// call permission is ever needed.
    static func launchCall(phoneNumber: String) {
        guard let encoded = phoneNumber.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "tel://\(encoded)") else { return }
        UIApplication.shared.open(url)
    }

    /// No-op if `url` doesn't pass `SafeUrl` (unsafe scheme, malformed, or
    /// blank).
    static func launchWebsite(_ url: String) {
        guard let safe = SafeUrl.sanitize(url), let target = URL(string: safe) else { return }
        UIApplication.shared.open(target)
    }

    /// Delegates to `EventKit`'s event-edit UI so the user always confirms
    /// (or edits) before it's actually saved — mirrors Android's
    /// `ACTION_INSERT` delegation to the calendar app, never writing directly
    /// via `EKEventStore.save` without user confirmation. Missing
    /// `Event.endAt` defaults to a 2-hour duration.
    @MainActor
    static func launchAddToCalendar(event: Event, zone: TimeZone) {
        let store = EKEventStore()
        let ekEvent = EKEvent(eventStore: store)
        ekEvent.title = event.title
        ekEvent.startDate = event.startAt
        ekEvent.endDate = event.endAt ?? event.startAt.addingTimeInterval(defaultEventDurationSeconds)
        ekEvent.timeZone = zone
        ekEvent.location = [event.venueName, event.address?.line1, event.city].compactMap { $0 }.joined(separator: ", ")
        ekEvent.notes = [event.description?.prefix(500).description, SafeUrl.sanitize(event.ticketUrl) ?? SafeUrl.sanitize(event.sourceUrl)]
            .compactMap { $0 }
            .joined(separator: "\n")
        ekEvent.calendar = store.defaultCalendarForNewEvents

        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
              let root = scene.windows.first?.rootViewController else { return }
        let controller = EKEventEditViewController()
        controller.event = ekEvent
        controller.eventStore = store
        root.present(controller, animated: true)
    }

    /// Copies `text` to the clipboard — callers show their own confirmation;
    /// this never copies without an explicit user tap.
    static func copyToClipboard(_ text: String) {
        UIPasteboard.general.string = text
    }

    private static let defaultEventDurationSeconds: TimeInterval = 2 * 60 * 60

    private static func addressLine(_ address: Address) -> String {
        [address.line1, address.city, address.state, address.postalCode].joined(separator: ", ")
    }
}
