import Foundation

/// Meaningful phases of a single, non-streaming search call — timed by elapsed wall-clock, never a fabricated percentage.
enum BusinessDiscoverySearchPhase { case checkingCache, searchingSources, structuringDetails, validatingResults }

struct BusinessDiscoveryUiState {
    var destinationLabel: String = ""
    var destinationGeo: GeoLocation?
    var selectedCategories: Set<String> = []
    var radiusMiles: Double = 25.0
    var quota: BusinessDiscoveryQuotaState?
    /// `nil` until a search has actually been attempted.
    var backendAvailable: Bool?
    var searchPhase: BusinessDiscoverySearchPhase?
    var hasSearched: Bool = false
    var resultStatus: BusinessDiscoveryResultStatus?
    var resultMessage: String?
    var candidates: [DiscoveredBusinessCandidate] = []
    var searchError: DomainError?
    var transientMessage: String?

    var isSearching: Bool { searchPhase != nil }
    var canSearch: Bool { destinationGeo != nil && quota?.remaining != 0 }
}

enum BusinessDiscoveryUiAction {
    case search
    case toggleCategory(String)
    case setRadiusMiles(Double)
    case transientMessageShown
}
