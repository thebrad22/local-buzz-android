import Foundation

enum TripsTab: CaseIterable, Hashable {
    case upcoming, past, archived

    var label: String {
        switch self {
        case .upcoming: return "Upcoming"
        case .past: return "Past"
        case .archived: return "Archived"
        }
    }
}

/// Per-card summary derived from a one-shot item fetch
/// (`TripRepository.getTripItems`) — see `TripsViewModel`'s doc comment for
/// why this isn't a live listener per card. Mirrors Android's
/// `TripCardUiModel`.
struct TripCardUiModel: Identifiable {
    let trip: Trip
    let itemCount: Int
    let plannedDayCount: Int
    let totalDayCount: Int
    let nextActivityLabel: String?
    let hasConflict: Bool
    let isFromCache: Bool

    var id: String { trip.id }
}

struct TripsUiState {
    var selectedTab: TripsTab = .upcoming
    var isLoading = true
    var upcoming: [TripCardUiModel] = []
    var past: [TripCardUiModel] = []
    var archived: [TripCardUiModel] = []
    var isOffline = false
    var error: DomainError?
    var isSignedOut = false

    var currentTabTrips: [TripCardUiModel] {
        switch selectedTab {
        case .upcoming: return upcoming
        case .past: return past
        case .archived: return archived
        }
    }
}

enum TripsUiAction {
    case tabSelected(TripsTab)
    case retry
}
