import Foundation

/// This screen doubles as both `APP_SPEC.md`'s "Add LocalBuzz event" flow
/// and this chunk's brief's "Find Events preparation screen" — one screen
/// serves both rather than duplicating the saved/nearby-events list. Mirrors
/// Android's `AddEventUiState`.
struct AddEventUiState {
    var isLoading = true
    var destinationLabel: String?
    var destinationConfigured = false
    var tripStartDate: CalendarDate?
    var tripEndDate: CalendarDate?
    var tripInterests: [String] = []
    var discoveryResult: ExternalEventDiscoveryResult?
    var savedEvents: [Event] = []
    var nearbyEvents: [Event] = []
    /// `Event.id`s already present in this trip's itinerary.
    var addedEventIds: Set<String> = []
    var error: DomainError?
    var addingEventId: String?
    var transientMessage: String?
}

enum AddEventUiAction {
    case addEvent(Event)
    case retry
    case transientMessageShown
}
