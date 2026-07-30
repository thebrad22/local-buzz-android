import Foundation

struct TripMapUiState {
    var isLoading = true
    var trip: Trip?
    var availableDays: [CalendarDate] = []
    /// `nil` means "all days".
    var selectedDay: CalendarDate?
    var itemsForSelectedScope: [TripItem] = []
    var selectedItemId: String?
    var showList = false
    var error: DomainError?

    var markers: [TripItem] { itemsForSelectedScope.filter { $0.geo != nil } }
    var selectedItem: TripItem? { itemsForSelectedScope.first { $0.id == selectedItemId } }
}

enum TripMapUiAction {
    case daySelected(CalendarDate?)
    case itemSelected(String?)
    case toggleListView
    case retry
}
