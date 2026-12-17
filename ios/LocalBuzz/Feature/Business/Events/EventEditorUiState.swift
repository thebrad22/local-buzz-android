import Foundation

/// Mirrors Android's `EventEditorUiState`.
struct EventEditorUiState {
    var isLoading: Bool = true
    var error: DomainError?
    var isEditMode: Bool = false
    var eventId: String?
    var status: EventStatus = .draft

    var title: String = ""
    var category: EventCategory = .other
    var description: String = ""
    var imageLocalURL: URL?
    var imageRemoteUrl: String?
    var imageUploadProgress: Float?

    var venueName: String = ""
    var addressLine1: String = ""
    var city: String = ""
    var state: String = ""
    var postalCode: String = ""
    var country: String = ""
    var geo: GeoLocation?
    var geohash: String?
    var timezone: String = ""

    var startAtEpochSeconds: Int64?
    var endAtEpochSeconds: Int64?
    var recurrence: String = ""

    var costType: CostType = .free
    var minPrice: String = ""
    var maxPrice: String = ""
    var currency: String = ""
    var ticketUrl: String = ""
    var capacity: String = ""
    var ageRestriction: String = ""
    var familyFriendly: Bool = true

    var isSaving: Bool = false
    var fieldErrors: [String] = []
    var transientMessage: String?
    var didDelete: Bool = false
    var duplicatedEventId: String?
    var showPreview: Bool = false
}

/// Mirrors Android's `EventEditorAction`.
enum EventEditorAction {
    case retry
    case titleChanged(String)
    case categorySelected(EventCategory)
    case descriptionChanged(String)
    case imageSelected(URL)
    case removeImage
    case venueChanged(String)
    case addressLine1Changed(String)
    case cityChanged(String)
    case stateChanged(String)
    case postalCodeChanged(String)
    case countryChanged(String)
    case timezoneChanged(String)
    case startAtChanged(Int64)
    case endAtChanged(Int64?)
    case recurrenceChanged(String)
    case costTypeSelected(CostType)
    case minPriceChanged(String)
    case maxPriceChanged(String)
    case currencyChanged(String)
    case ticketUrlChanged(String)
    case capacityChanged(String)
    case ageRestrictionChanged(String)
    case familyFriendlyChanged(Bool)
    case togglePreview
    case saveDraft
    case publish
    case unpublish
    case duplicate
    case softDelete
    case transientMessageShown
}
