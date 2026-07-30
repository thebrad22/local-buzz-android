import Foundation

struct ItineraryItemUiModel: Identifiable {
    let item: TripItem
    let conflicts: [TripConflict]
    let distanceFromPreviousMiles: Double?

    var id: String { item.id }
}

struct DayUiModel: Identifiable {
    let date: CalendarDate
    let items: [ItineraryItemUiModel]

    var id: String { date.isoString }
}

struct TripDetailUiState {
    var isLoading = true
    var trip: Trip?
    var days: [DayUiModel] = []
    var unscheduledItems: [ItineraryItemUiModel] = []
    var hasBlockingConflicts = false
    var isOffline = false
    var error: DomainError?
    var pendingDeleteItemId: String?
    var transientMessage: String?

    var hasAnyItems: Bool { days.contains { !$0.items.isEmpty } || !unscheduledItems.isEmpty }
}

enum TripDetailUiAction {
    case retry
    case moveItemUp(itemId: String)
    case moveItemDown(itemId: String)
    case requestDeleteItem(itemId: String)
    case confirmDeleteItem
    case dismissDeleteItem
    case transientMessageShown
}
