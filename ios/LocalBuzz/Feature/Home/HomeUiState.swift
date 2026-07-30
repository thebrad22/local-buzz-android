import Foundation

/// Which named Home section an action (`.loadMore`, `.retrySection`) applies
/// to. Mirrors Android's `feature.home.HomeSection`.
enum HomeSection: CaseIterable {
    case recommended, today, weekend, specials, newBusinesses
}

/// Presentation-facing summary of the active discovery location — never
/// exposes raw coordinates (`APP_SPEC.md`: "do not show exact latitude and
/// longitude in normal UI"). Mirrors Android's `feature.home.ActiveLocationUi`.
struct ActiveLocationUi {
    let label: String
    let source: LocationSource
    let accuracyCategory: LocationAccuracyCategory
    var isDefault: Bool

    /// One of the exact state strings `APP_SPEC.md` calls for.
    var sourceDescription: String {
        switch source {
        case .device:
            return accuracyCategory == .precise ? "Using your precise device location" : "Using approximate device location"
        case .geocoder, .manual:
            return "Using your selected location"
        case .deferred:
            return "Location not configured"
        }
    }
}

/// The location-selector bottom sheet's own content state — kept as a
/// nested type rather than flattening every field into `HomeUiState`, per
/// the same "explicit section states" spirit `APP_SPEC.md` asks for. Mirrors
/// Android's `feature.home.LocationSheetUiState`.
struct LocationSheetUiState {
    var radiusMiles: Int = 25
    var isCurrentLocationDefault = false
    var recentLocations: [LocationSelection] = []
    var searchQuery: String = ""
    var searchResults: [LocationSelection] = []
    var isSearching = false
    var isFetchingDeviceLocation = false
    var showManualEntry = false
    var manualCity: String = ""
    var manualState: String = ""
    var manualCountry: String = ""
    var manualPostalCode: String = ""
    var showRadiusPicker = false
    var permissionState: LocationPermissionState = .notRequested
    var errorMessage: String?
}

/// Mirrors Android's `feature.home.ReportSheetUiState`.
struct ReportSheetUiState {
    let entityType: ReportEntityType
    let entityId: String
    var selectedReason: String?
    var details: String = ""
    var isSubmitting = false
    var didSubmit = false
    var errorMessage: String?
}

/// Home's full, typed, immutable-per-emission UI state (`APP_SPEC.md`'s
/// suggested structure, realized with domain-specific types rather than
/// generic maps). Every feed section is independently `SectionUiState` — one
/// section's `.error`/`.empty` never implies anything about another
/// section's state. Mirrors Android's `feature.home.HomeUiState`.
struct HomeUiState {
    var isSignedIn = true
    var isInitialLoading = true
    var isRefreshing = false
    var activeLocation: ActiveLocationUi?
    var activeRadiusMiles: Int = 25
    /// The resolved active-location timezone (falls back to the device
    /// zone) — cards format event/special/business times in this zone
    /// rather than each recomputing its own resolution logic.
    var activeTimeZone: TimeZone = .current
    var selectedCategory: HomeCategoryChip = .all
    var recommended: SectionUiState<FeedItem> = .loading
    var today: SectionUiState<FeedItem> = .loading
    var weekend: SectionUiState<FeedItem> = .loading
    var specials: SectionUiState<FeedItem> = .loading
    var newBusinesses: SectionUiState<FeedItem> = .loading
    var savedItemIds: Set<String> = []
    var pendingSaveIds: Set<String> = []
    var offlineState: HomeOfflineState = .onlineFresh
    var lastSuccessfulRefresh: Date?
    var errorMessage: String?
    var isLocationSheetOpen = false
    var locationSheet = LocationSheetUiState()
    var reportSheet: ReportSheetUiState?
    var transientMessage: String?

    var hidesTodaySection: Bool { selectedCategory.hidesTodayWeekendSections }
    var hidesWeekendSection: Bool { selectedCategory.hidesTodayWeekendSections }
    var hidesSpecialsSection: Bool { selectedCategory.hidesSpecialsSection }
    var hidesNewBusinessesSection: Bool { selectedCategory.hidesNewBusinessesSection }
}

/// Mirrors Android's `feature.home.HomeUiAction` sealed interface.
enum HomeUiAction {
    case refresh
    case selectCategory(HomeCategoryChip)

    case openLocationSelector
    case dismissLocationSelector
    case useCurrentLocation
    case locationPermissionResult(LocationPermissionState)
    case searchLocationQueryChanged(String)
    case selectLocation(LocationSelection)
    case showManualLocationEntry
    case manualCityChanged(String)
    case manualStateChanged(String)
    case manualCountryChanged(String)
    case manualPostalCodeChanged(String)
    case submitManualLocation
    case clearTemporaryLocation
    case setDefaultLocation
    case openRadiusPicker
    case dismissRadiusPicker
    case changeRadius(Int)

    case openEvent(String)
    case openSpecial(String)
    case openBusiness(String)
    case openNotifications

    case saveItem(SavedItemEntityType, String)
    case unsaveItem(SavedItemEntityType, String)

    /// Analytics-only — the actual Sharesheet/map intent is fired by the
    /// view (needs the environment `HomeShareTextBuilder`/`ExternalIntents`
    /// call site, which `HomeViewModel` deliberately never holds).
    case shareItem(SavedItemEntityType, String)
    case openDirections(SavedItemEntityType, String)

    case openReportSheet(ReportEntityType, String)
    case dismissReportSheet
    case reportReasonSelected(String)
    case reportDetailsChanged(String)
    case submitReport

    case loadMore(HomeSection)
    case retrySection(HomeSection)

    case errorMessageShown
    case transientMessageShown
}

/// The report-reason vocabulary (`APP_SPEC.md`) — stable strings written to
/// `reports/{reportId}.reason`, not a raw enum, since the report reads back
/// as plain English on any future moderator tooling. Mirrors Android's
/// `feature.home.ReportReasons`.
enum ReportReasons {
    static let incorrectInformation = "Incorrect information"
    static let cancelledOrExpired = "Cancelled or expired"
    static let spam = "Spam"
    static let misleadingPromotion = "Misleading promotion"
    static let inappropriateContent = "Inappropriate content"
    static let duplicate = "Duplicate"
    static let other = "Other"

    static let all = [
        incorrectInformation, cancelledOrExpired, spam,
        misleadingPromotion, inappropriateContent, duplicate, other,
    ]
}
