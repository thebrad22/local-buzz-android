import Foundation

/// Item types a user can hand-create/edit from this screen — `.localEvent`/
/// `.externalEvent` are added via "Add LocalBuzz event"/Find Events instead.
let editableItemTypes: [TripItemType] = [.custom, .meal, .travel, .lodging]

struct ItemEditorUiState {
    var isLoading = true
    var loadError = false
    var isEditMode = false
    /// `true` when editing a `.localEvent`/`.externalEvent` item ("preserve
    /// source status", `TRIPS.md`) — only schedule/notes/fixed stay editable.
    var isFactLocked = false
    var itemType: TripItemType = .custom
    var title = ""
    var date: CalendarDate?
    var startTime: String?
    var endTime: String?
    var venueName = ""
    var addressLine1 = ""
    var city = ""
    var state = ""
    var postalCode = ""
    var country = ""
    var latitude = ""
    var longitude = ""
    var costLabel = ""
    var notes = ""
    var isFixed = false
    var tripStartDate = CalendarDate.from(date: Date(), zone: .current)
    var tripEndDate = CalendarDate.from(date: Date(), zone: .current)
    var fieldErrors: [String: String] = [:]
    var isSaving = false
    var saveError: String?
    var didSave = false
    var pendingDelete = false
    var didDelete = false
}

enum ItemEditorUiAction {
    case typeChanged(TripItemType)
    case titleChanged(String)
    case dateChanged(CalendarDate)
    case dateCleared
    case startTimeChanged(String)
    case endTimeChanged(String)
    case venueChanged(String)
    case addressLine1Changed(String)
    case cityChanged(String)
    case stateChanged(String)
    case postalCodeChanged(String)
    case countryChanged(String)
    case latitudeChanged(String)
    case longitudeChanged(String)
    case costLabelChanged(String)
    case notesChanged(String)
    case isFixedChanged(Bool)
    case save
    case saveErrorShown
    case requestDelete
    case confirmDelete
    case dismissDelete
}
