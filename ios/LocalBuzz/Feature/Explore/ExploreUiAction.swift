import Foundation

/// Mirrors Android's `feature.explore.ExploreUiAction` sealed interface.
enum ExploreUiAction {
    case searchQueryChanged(String)
    case searchSubmitted(String)
    case recentSearchSelected(RecentSearchEntry)
    case recentSearchRemoved(String)
    case recentSearchHistoryCleared
    case shortcutSelected(ExploreShortcut)
    case categorySuggestionSelected(String)

    case filtersScreenOpened
    case filtersScreenDismissed
    case filtersApplied(ExploreFilters)
    case filtersCleared

    case sortMenuOpened
    case sortMenuDismissed
    case sortSelected(ExploreSortOption)

    case displayModeChanged(ExploreDisplayMode)
    case markerSelected(String?)

    /// Map mode's "Search this area" — re-runs the search centered on the
    /// panned/zoomed map viewport without changing the user's chosen
    /// destination or default location.
    case searchThisArea(latitude: Double, longitude: Double)

    case destinationSheetOpened
    case destinationSheetDismissed
    case useCurrentLocation
    case destinationSearchQueryChanged(String)
    case destinationSelected(LocationSelection)
    case showManualDestinationEntry
    case manualDestinationCityChanged(String)
    case manualDestinationStateChanged(String)
    case manualDestinationCountryChanged(String)
    case manualDestinationPostalCodeChanged(String)
    case submitManualDestination
    case clearDestinationToDefault
    case setDestinationAsDefault

    case openEvent(String)
    case openSpecial(String)
    case openBusiness(String)
    case saveItem(SavedItemEntityType, String)
    case unsaveItem(SavedItemEntityType, String)
    case shareItem(SavedItemEntityType)
    case openDirections(SavedItemEntityType)

    case loadMore
    case retry

    case errorMessageShown
    case transientMessageShown
}
