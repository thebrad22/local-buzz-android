import Foundation

struct EditTripUiState {
    var isLoading = true
    var loadError = false
    var name = ""
    var destinationLabel = ""
    var startDate: CalendarDate?
    var endDate: CalendarDate?
    var interests: Set<String> = []
    var travelerType: String?
    var budget: String?
    var pace: TripPace = .balanced
    var transportMode: TransportMode = .mixed
    var status: TripStatus = .active
    var fieldErrors: [String: String] = [:]
    var isSaving = false
    var saveError: String?
    var didSave = false
    var pendingDelete = false
    var didDelete = false
}

enum EditTripUiAction {
    case nameChanged(String)
    case startDateChanged(CalendarDate)
    case endDateChanged(CalendarDate)
    case interestToggled(String)
    case paceChanged(TripPace)
    case transportModeChanged(TransportMode)
    case archiveToggled
    case save
    case saveErrorShown
    case requestDelete
    case confirmDelete
    case dismissDelete
}
