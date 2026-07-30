import Foundation

/// Meaningful phases of a single, non-streaming search call — an honest
/// sequence of what's actually happening, timed by elapsed wall-clock (never
/// a fabricated percentage; see `TripEventDiscoveryViewModel`'s doc
/// comment). Mirrors Android's `EventDiscoverySearchPhase`.
enum EventDiscoverySearchPhase {
    case checkingCache, searchingSources, structuringDetails, validatingResults
}

struct TripEventDiscoveryUiState {
    var isLoadingTrip = true
    var tripNotFound = false
    var destinationLabel = ""
    var destinationGeo: GeoLocation?
    var destinationTimezone: String?
    var startDate: CalendarDate?
    var endDate: CalendarDate?
    var selectedCategories: Set<EventCategory> = []
    var freeOnly = false
    var familyFriendly = false
    var radiusMiles = 25.0
    var quota: EventDiscoveryQuotaState?
    /// `nil` until a search has actually been attempted — this screen never
    /// claims to know backend availability before asking.
    var backendAvailable: Bool?
    var searchPhase: EventDiscoverySearchPhase?
    var hasSearched = false
    var resultStatus: EventDiscoveryResultStatus?
    var resultMessage: String?
    var candidates: [DiscoveredEventCandidate] = []
    var searchError: DomainError?
    var savingCandidateId: String?
    var savedCandidateIds: Set<String> = []
    var transientMessage: String?

    var isSearching: Bool { searchPhase != nil }
    var canSearch: Bool { destinationGeo != nil && startDate != nil && endDate != nil && quota?.remaining != 0 }
}

enum TripEventDiscoveryUiAction {
    case search
    case retryLoadTrip
    case toggleCategory(EventCategory)
    case setFreeOnly(Bool)
    case setFamilyFriendly(Bool)
    case setRadiusMiles(Double)
    case saveCandidate(DiscoveredEventCandidate)
    case transientMessageShown
}
