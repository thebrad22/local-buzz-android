import Foundation

enum ExploreDisplayMode: Equatable { case list, map }

/// Quick shortcuts surfaced on the landing screen. Mirrors Android's
/// `feature.explore.ExploreShortcut`.
enum ExploreShortcut: CaseIterable {
    case today, tomorrow, weekend, free, family

    var label: String {
        switch self {
        case .today: return "Today"
        case .tomorrow: return "Tomorrow"
        case .weekend: return "This weekend"
        case .free: return "Free"
        case .family: return "Family-friendly"
        }
    }

    func applying(to base: ExploreFilters) -> ExploreFilters {
        var filters = base
        switch self {
        case .today: filters.dateFilter = .today
        case .tomorrow: filters.dateFilter = .tomorrow
        case .weekend: filters.dateFilter = .weekend
        case .free: filters.priceFilter = .free
        case .family:
            filters.familyFriendlyOnly = true
            filters.resultTypes = [.events]
        }
        return filters
    }
}

/// A fixed, honest suggestion list — not personalized, not fabricated
/// "trending" copy; ids match `EventCategory`'s raw value so selecting one
/// sets `ExploreFilters.category` directly.
struct ExploreCategorySuggestion: Identifiable {
    let id: String
    let label: String
}

let exploreSuggestedCategories: [ExploreCategorySuggestion] = [
    ExploreCategorySuggestion(id: "food", label: "Food & Drink"),
    ExploreCategorySuggestion(id: "live_music", label: "Live Music"),
    ExploreCategorySuggestion(id: "family", label: "Family"),
    ExploreCategorySuggestion(id: "nightlife", label: "Nightlife"),
    ExploreCategorySuggestion(id: "arts_culture", label: "Arts"),
    ExploreCategorySuggestion(id: "outdoors", label: "Outdoors"),
    ExploreCategorySuggestion(id: "community", label: "Community"),
    ExploreCategorySuggestion(id: "shopping", label: "Sales & Deals"),
]

struct ExploreActiveLocationUi {
    let label: String
    let source: LocationSource
    let accuracyCategory: LocationAccuracyCategory
    var isDefault: Bool
    /// Nil for the same reason `LocationSelection.geo` is — a deferred or
    /// ungeocodable manual entry. Lets the "Discover businesses" prompt seed
    /// its own search from Explore's current location without re-resolving it.
    var geo: GeoLocation?
}

struct ExploreDestinationSheetUi {
    var searchQuery: String = ""
    var isSearching = false
    var searchResults: [LocationSelection] = []
    var recentDestinations: [LocationSelection] = []
    var isFetchingDeviceLocation = false
    var showManualEntry = false
    var manualCity: String = ""
    var manualState: String = ""
    var manualCountry: String = ""
    var manualPostalCode: String = ""
    var errorMessage: String?
}

/// Mirrors Android's `feature.explore.ExploreResultsStatus` sealed interface.
enum ExploreResultsStatus {
    case initialLoading
    case content(items: [FeedItem], hasMore: Bool, isLoadingMore: Bool)
    case empty
    case error(message: String)
}

enum ExploreOfflineState { case onlineFresh, onlineRefreshing, offlineCached, offlineNoCache }

struct ExploreUiState {
    var isSignedIn = false
    var isInitialLoading = true
    var searchQuery: String = ""
    var activeLocation: ExploreActiveLocationUi?
    var activeTimeZone: TimeZone = .current
    var filters = ExploreFilters()
    var sort: ExploreSortOption = .recommended
    var displayMode: ExploreDisplayMode = .list
    var hasSearched = false
    var resultsStatus: ExploreResultsStatus = .empty
    var offlineState: ExploreOfflineState = .onlineFresh
    var recentSearches: [RecentSearchEntry] = []
    var trendingNearby: [FeedItem] = []
    var isTrendingLoading = false
    var savedItemIds: Set<String> = []
    var pendingSaveIds: Set<String> = []
    var selectedMapItemId: String?
    var isFiltersScreenOpen = false
    var isSortMenuOpen = false
    var isDestinationSheetOpen = false
    var destinationSheet = ExploreDestinationSheetUi()
    var errorMessage: String?
    var transientMessage: String?

    var availableSortOptions: [ExploreSortOption] { ExploreSortOption.availableFor(filters.resultTypes) }
}
