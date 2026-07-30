import Foundation

/// Explore's coordinator view model — combines `ExploreDestinationController`
/// (destination selection, kept independent of Home's own location store),
/// `SearchAndFilterExploreResultsUseCase` (network fetch + filter + sort),
/// and `ExploreResultsBuilder` (pure re-filter/re-sort with no new fetch).
/// One instance is shared across every Explore sub-screen (landing, results,
/// filters, map, destination) via `@StateObject` at the flow root — the
/// SwiftUI/`NavigationStack` equivalent of Android's back-stack-scoped
/// `hiltViewModel(exploreEntry)`. Mirrors Android's `feature.explore.ExploreViewModel`.
@MainActor
final class ExploreViewModel: ObservableObject {
    @Published private(set) var uiState = ExploreUiState()

    private let authRepository: AuthRepository
    private let userRepository: UserRepository
    private let savedItemRepository: SavedItemRepository
    private let destinationController: ExploreDestinationController
    private let recentSearchesStore: RecentSearchesStore
    private let searchAndFilter: SearchAndFilterExploreResultsUseCase
    private let analyticsLogger: AnalyticsLogger
    private let locationDiscoveryTrigger: LocationDiscoveryTrigger

    private let uid: String?
    private let restored: ExploreStateHandleStore.Restored?

    private var effectiveLocation: LocationSelection?
    private var effectiveZone: TimeZone = .current

    /// The last successfully-fetched raw batch, kept so a sort/text-only
    /// change can be re-applied locally without a new Firestore query.
    private var lastBundle: ExploreSearchBundle?
    private var lastQuery: ExploreSearchQuery?
    private var searchTask: Task<Void, Never>?
    private var destinationSearchTask: Task<Void, Never>?
    private var savedItemsObservationTask: Task<Void, Never>?

    private static let trendingLimitPerType = 20
    private static let trendingDisplayCount = 8
    private static let destinationSearchDebounceNanoseconds: UInt64 = 400_000_000

    init(dependencies: AppDependencies) {
        self.authRepository = dependencies.authRepository
        self.userRepository = dependencies.userRepository
        self.savedItemRepository = dependencies.savedItemRepository
        self.destinationController = dependencies.exploreDestinationController
        self.recentSearchesStore = dependencies.recentSearchesStore
        self.searchAndFilter = SearchAndFilterExploreResultsUseCase(exploreRepository: dependencies.exploreRepository)
        self.analyticsLogger = dependencies.analyticsLogger
        self.locationDiscoveryTrigger = dependencies.locationDiscoveryTrigger

        self.uid = dependencies.authRepository.currentUser()?.uid
        let restored = ExploreStateHandleStore.restore()
        self.restored = restored
        self.uiState = ExploreUiState(
            isSignedIn: uid != nil,
            searchQuery: restored?.searchQuery ?? "",
            filters: restored?.filters ?? ExploreFilters(),
            sort: restored?.sort ?? .recommended,
            displayMode: restored?.displayMode ?? .list,
            hasSearched: restored != nil
        )

        observeSavedItems()
        Task { await initialize() }
    }

    func onAction(_ action: ExploreUiAction) {
        switch action {
        case .searchQueryChanged(let value): uiState.searchQuery = value
        case .searchSubmitted(let value): submitSearch(value)
        case .recentSearchSelected(let entry): selectRecentSearch(entry)
        case .recentSearchRemoved(let id): removeRecentSearch(id)
        case .recentSearchHistoryCleared: clearRecentSearches()
        case .shortcutSelected(let shortcut): applyShortcut(shortcut)
        case .categorySuggestionSelected(let categoryId): applyCategorySuggestion(categoryId)

        case .filtersScreenOpened: uiState.isFiltersScreenOpen = true
        case .filtersScreenDismissed: uiState.isFiltersScreenOpen = false
        case .filtersApplied(let filters): applyFilters(filters)
        case .filtersCleared: applyFilters(ExploreFilters())

        case .sortMenuOpened: uiState.isSortMenuOpen = true
        case .sortMenuDismissed: uiState.isSortMenuOpen = false
        case .sortSelected(let option): applySort(option)

        case .displayModeChanged(let mode):
            uiState.displayMode = mode
            persistState()
        case .markerSelected(let id): uiState.selectedMapItemId = id
        case .searchThisArea(let lat, let lng):
            Task { await runFullSearch(overrideCenter: GeoLocation(latitude: lat, longitude: lng)) }

        case .destinationSheetOpened: openDestinationSheet()
        case .destinationSheetDismissed: uiState.isDestinationSheetOpen = false
        case .useCurrentLocation: useCurrentLocation()
        case .destinationSearchQueryChanged(let value): onDestinationSearchQueryChanged(value)
        case .destinationSelected(let selection): selectDestination(selection)
        case .showManualDestinationEntry: uiState.destinationSheet.showManualEntry = true
        case .manualDestinationCityChanged(let value): uiState.destinationSheet.manualCity = value
        case .manualDestinationStateChanged(let value): uiState.destinationSheet.manualState = value
        case .manualDestinationCountryChanged(let value): uiState.destinationSheet.manualCountry = value
        case .manualDestinationPostalCodeChanged(let value): uiState.destinationSheet.manualPostalCode = value
        case .submitManualDestination: submitManualDestination()
        case .clearDestinationToDefault: clearDestinationToDefault()
        case .setDestinationAsDefault: setDestinationAsDefault()

        case .openEvent: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "event", "surface": "explore"])
        case .openSpecial: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "special", "surface": "explore"])
        case .openBusiness: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "business", "surface": "explore"])
        case .saveItem(let type, let id): saveItem(type, id)
        case .unsaveItem(let type, let id): unsaveItem(type, id)
        case .shareItem(let type): analyticsLogger.logEvent("content_shared", params: ["content_type": type.rawValue, "surface": "explore"])
        case .openDirections(let type): analyticsLogger.logEvent("directions_opened", params: ["content_type": type.rawValue, "surface": "explore"])

        case .loadMore: loadMore()
        case .retry: Task { await runFullSearch() }

        case .errorMessageShown: uiState.errorMessage = nil
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    // MARK: Initialization

    private func initialize() async {
        let storedDestination = await destinationController.activeDestination()
        let destination = storedDestination ?? (await defaultLocationFallback())
        let isDefault = storedDestination == nil && destination != nil
        applyLocationInternals(destination)
        uiState.activeLocation = destination.map { $0.toActiveLocationUi(isDefault: isDefault) }
        uiState.isInitialLoading = false
        await loadRecentSearches()
        loadTrendingNearby()
        if restored != nil { await runFullSearch() }
    }

    private func persistState() {
        ExploreStateHandleStore.save(searchQuery: uiState.searchQuery, filters: uiState.filters, sort: uiState.sort, displayMode: uiState.displayMode)
    }

    private func defaultLocationFallback() async -> LocationSelection? {
        guard let uid else { return nil }
        let result = await userRepository.getPrivateProfile(uid: uid)
        return result.value?.toLocationSelectionOrNull()
    }

    private func applyLocationInternals(_ selection: LocationSelection?) {
        effectiveLocation = selection
        effectiveZone = selection?.timezone.flatMap(TimeZone.init(identifier:)) ?? .current
        uiState.activeTimeZone = effectiveZone
        triggerWeeklyDiscoveryIfNeeded(selection)
    }

    /// Fire-and-forget — never awaited, never lets a slow/failed Gemini call
    /// delay or fail the destination-open flow that reaches here.
    private func triggerWeeklyDiscoveryIfNeeded(_ selection: LocationSelection?) {
        guard let geo = selection?.geo, let label = selection?.label else { return }
        Task { await locationDiscoveryTrigger.maybeTriggerWeeklyDiscovery(destinationLabel: label, geo: geo) }
    }

    private func loadRecentSearches() async {
        uiState.recentSearches = await recentSearchesStore.loadRecentSearches()
    }

    private func loadTrendingNearby() {
        guard let geo = effectiveLocation?.geo else {
            uiState.trendingNearby = []
            uiState.isTrendingLoading = false
            return
        }
        Task {
            uiState.isTrendingLoading = true
            let query = ExploreSearchQuery(searchText: "", filters: ExploreFilters(), sort: .mostPopular, center: geo, limitPerType: Self.trendingLimitPerType)
            let result = await searchAndFilter(query: query, zone: effectiveZone)
            uiState.isTrendingLoading = false
            uiState.trendingNearby = Array(result.outcome.items.prefix(Self.trendingDisplayCount))
        }
    }

    // MARK: Search

    private func submitSearch(_ query: String) {
        uiState.searchQuery = query
        uiState.hasSearched = true
        persistState()
        analyticsLogger.logEvent("explore_searched")
        Task {
            if !query.trimmingCharacters(in: .whitespaces).isEmpty {
                await recentSearchesStore.addRecentSearch(searchText: query, destinationLabel: effectiveLocation?.label, resultType: soleResultTypeOrNull())
                await loadRecentSearches()
            }
            if lastBundle == nil { await runFullSearch() } else { await reapplyLocalFilters() }
        }
    }

    private func selectRecentSearch(_ entry: RecentSearchEntry) {
        var filters = uiState.filters
        if let type = entry.resultType { filters.resultTypes = [type] }
        uiState.searchQuery = entry.searchText
        applyFilters(filters)
    }

    private func removeRecentSearch(_ id: String) {
        Task {
            await recentSearchesStore.removeRecentSearch(id: id)
            await loadRecentSearches()
        }
    }

    private func clearRecentSearches() {
        Task {
            await recentSearchesStore.clearRecentSearches()
            await loadRecentSearches()
        }
    }

    private func applyShortcut(_ shortcut: ExploreShortcut) {
        analyticsLogger.logEvent("explore_shortcut_selected", params: ["shortcut": String(describing: shortcut)])
        applyFilters(shortcut.applying(to: uiState.filters))
    }

    private func applyCategorySuggestion(_ categoryId: String) {
        var filters = uiState.filters
        filters.category = categoryId
        applyFilters(filters)
    }

    private func applyFilters(_ filters: ExploreFilters) {
        let previous = uiState.filters
        let needsRefetch = previous.resultTypes != filters.resultTypes || previous.category != filters.category || previous.radiusMiles != filters.radiusMiles
        let availableSort = ExploreSortOption.availableFor(filters.resultTypes)
        let sort = availableSort.contains(uiState.sort) ? uiState.sort : (availableSort.first ?? .recommended)
        uiState.filters = filters
        uiState.sort = sort
        uiState.isFiltersScreenOpen = false
        uiState.hasSearched = true
        persistState()
        Task {
            if needsRefetch || lastBundle == nil { await runFullSearch() } else { await reapplyLocalFilters() }
        }
    }

    private func applySort(_ option: ExploreSortOption) {
        uiState.sort = option
        uiState.isSortMenuOpen = false
        persistState()
        Task { await reapplyLocalFilters() }
    }

    private func soleResultTypeOrNull() -> ExploreResultType? {
        uiState.filters.resultTypes.count == 1 ? uiState.filters.resultTypes.first : nil
    }

    private func runFullSearch(overrideCenter: GeoLocation? = nil) async {
        guard let geo = overrideCenter ?? effectiveLocation?.geo else {
            uiState.resultsStatus = .error(message: "Choose a location to search.")
            uiState.offlineState = .onlineFresh
            return
        }
        searchTask?.cancel()
        let task = Task { [weak self] in
            guard let self else { return }
            let hadContent: Bool
            if case .content = self.uiState.resultsStatus { hadContent = true } else { hadContent = false }
            self.uiState.resultsStatus = hadContent ? self.uiState.resultsStatus : .initialLoading
            if self.uiState.offlineState != .offlineCached, self.uiState.offlineState != .offlineNoCache {
                self.uiState.offlineState = .onlineRefreshing
            }
            let query = ExploreSearchQuery(
                searchText: self.uiState.searchQuery, filters: self.uiState.filters, sort: self.uiState.sort,
                center: geo, limitPerType: ExploreSearchQuery.defaultLimitPerType
            )
            let result = await self.searchAndFilter(query: query, zone: self.effectiveZone)
            if Task.isCancelled { return }
            self.lastBundle = result.bundle
            self.lastQuery = query
            self.applyOutcome(result.outcome, hadContentBefore: hadContent)
        }
        searchTask = task
        await task.value
    }

    /// Re-derives results from `lastBundle` with no new Firestore query —
    /// only valid when nothing that affects *what was fetched* (location,
    /// result types, category, radius) changed since that fetch.
    private func reapplyLocalFilters() async {
        guard let bundle = lastBundle, let query = lastQuery else {
            await runFullSearch()
            return
        }
        let updatedQuery = ExploreSearchQuery(
            searchText: uiState.searchQuery, filters: uiState.filters, sort: uiState.sort,
            center: query.center, limitPerType: ExploreSearchQuery.defaultLimitPerType
        )
        lastQuery = updatedQuery
        let outcome = ExploreResultsBuilder.build(bundle: bundle, query: updatedQuery, zone: effectiveZone, now: Date())
        let hadContentBefore: Bool
        if case .content = uiState.resultsStatus { hadContentBefore = true } else { hadContentBefore = false }
        applyOutcome(outcome, hadContentBefore: hadContentBefore)
    }

    private func applyOutcome(_ outcome: ExploreResultsOutcome, hadContentBefore: Bool) {
        let offlineState: ExploreOfflineState
        switch (outcome.anySucceeded, hadContentBefore, outcome.anyFromCache) {
        case (false, true, _): offlineState = .offlineCached
        case (false, false, _): offlineState = .offlineNoCache
        case (true, _, true): offlineState = .offlineCached
        default: offlineState = .onlineFresh
        }

        let status: ExploreResultsStatus
        if outcome.anySucceeded, !outcome.items.isEmpty {
            status = .content(items: outcome.items, hasMore: outcome.hasAnyMore, isLoadingMore: false)
        } else if outcome.anySucceeded {
            status = .empty
        } else if hadContentBefore {
            status = uiState.resultsStatus
        } else {
            status = .error(message: outcome.firstError?.toExploreErrorMessage() ?? "Couldn't load results. Check your connection and try again.")
        }
        uiState.resultsStatus = status
        uiState.offlineState = offlineState
    }

    private func loadMore() {
        guard let query = lastQuery else { return }
        guard case .content(let items, let hasMore, let isLoadingMore) = uiState.resultsStatus, !isLoadingMore, hasMore else { return }
        uiState.resultsStatus = .content(items: items, hasMore: hasMore, isLoadingMore: true)
        Task {
            let newLimit = min(query.limitPerType + ExploreSearchQuery.pageStep, ExploreSearchQuery.maxLimitPerType)
            var nextQuery = query
            nextQuery.limitPerType = newLimit
            let result = await searchAndFilter(query: nextQuery, zone: effectiveZone)
            lastBundle = result.bundle
            lastQuery = nextQuery
            applyOutcome(result.outcome, hadContentBefore: true)
        }
    }

    // MARK: Saved items

    private func observeSavedItems() {
        guard let uid else { return }
        savedItemsObservationTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.savedItemRepository.observeSavedItems(uid: uid) {
                if case .success(let items) = result {
                    self.uiState.savedItemIds = Set(items.map { FirestorePaths.savedItemId($0.entityType.rawValue, $0.entityId) })
                }
            }
        }
    }

    private func saveItem(_ entityType: SavedItemEntityType, _ entityId: String) {
        guard let uid else {
            uiState.transientMessage = "Sign in to save items."
            return
        }
        let itemId = FirestorePaths.savedItemId(entityType.rawValue, entityId)
        guard !uiState.pendingSaveIds.contains(itemId) else { return }
        uiState.savedItemIds.insert(itemId)
        uiState.pendingSaveIds.insert(itemId)
        Task {
            let result = await savedItemRepository.saveItem(uid: uid, entityType: entityType, entityId: entityId)
            uiState.pendingSaveIds.remove(itemId)
            switch result {
            case .success: analyticsLogger.logEvent("content_saved", params: ["content_type": entityType.rawValue, "surface": "explore"])
            case .failure:
                uiState.savedItemIds.remove(itemId)
                uiState.transientMessage = "Couldn't save — try again."
            }
        }
    }

    private func unsaveItem(_ entityType: SavedItemEntityType, _ entityId: String) {
        guard let uid else { return }
        let itemId = FirestorePaths.savedItemId(entityType.rawValue, entityId)
        guard !uiState.pendingSaveIds.contains(itemId) else { return }
        uiState.savedItemIds.remove(itemId)
        uiState.pendingSaveIds.insert(itemId)
        Task {
            let result = await savedItemRepository.unsaveItem(uid: uid, entityType: entityType, entityId: entityId)
            uiState.pendingSaveIds.remove(itemId)
            if case .failure = result {
                uiState.savedItemIds.insert(itemId)
                uiState.transientMessage = "Couldn't remove — try again."
            }
        }
    }

    // MARK: Destination

    private func openDestinationSheet() {
        Task {
            let recents = await destinationController.recentDestinations()
            uiState.isDestinationSheetOpen = true
            uiState.destinationSheet.recentDestinations = recents
            uiState.destinationSheet.errorMessage = nil
        }
    }

    private func useCurrentLocation() {
        Task {
            uiState.destinationSheet.isFetchingDeviceLocation = true
            uiState.destinationSheet.errorMessage = nil
            let result = await destinationController.useCurrentLocation()
            switch result {
            case .success(let selection): await applySelectedDestination(selection)
            case .permissionDenied: destinationError("Location permission is needed to use your current location.")
            case .permissionDeniedPermanently: destinationError("Location access is turned off for LocalBuzz. Enable it in Settings, or search for a city instead.")
            case .servicesDisabled: destinationError("Turn on location services, or search for a city instead.")
            case .unavailable: destinationError("Couldn't determine your location. Try searching for a city instead.")
            case .timeout: destinationError("That took too long. Try again or search for a city.")
            }
        }
    }

    private func destinationError(_ message: String) {
        uiState.destinationSheet.isFetchingDeviceLocation = false
        uiState.destinationSheet.errorMessage = message
    }

    private func onDestinationSearchQueryChanged(_ query: String) {
        uiState.destinationSheet.searchQuery = query
        destinationSearchTask?.cancel()
        guard !query.trimmingCharacters(in: .whitespaces).isEmpty else {
            uiState.destinationSheet.searchResults = []
            uiState.destinationSheet.isSearching = false
            return
        }
        destinationSearchTask = Task { [weak self] in
            guard let self else { return }
            try? await Task.sleep(nanoseconds: Self.destinationSearchDebounceNanoseconds)
            if Task.isCancelled { return }
            self.uiState.destinationSheet.isSearching = true
            let result = await self.destinationController.search(query)
            if Task.isCancelled { return }
            switch result {
            case .success(let selections):
                self.uiState.destinationSheet.isSearching = false
                self.uiState.destinationSheet.searchResults = selections
            case .failure:
                self.uiState.destinationSheet.isSearching = false
                self.uiState.destinationSheet.errorMessage = "Couldn't search right now."
            }
        }
    }

    private func selectDestination(_ selection: LocationSelection) {
        Task {
            await destinationController.selectDestination(selection)
            await applySelectedDestination(selection)
        }
    }

    private func submitManualDestination() {
        let sheet = uiState.destinationSheet
        guard !sheet.manualCity.trimmingCharacters(in: .whitespaces).isEmpty,
              !sheet.manualCountry.trimmingCharacters(in: .whitespaces).isEmpty else {
            uiState.destinationSheet.errorMessage = "Enter at least a city and country."
            return
        }
        Task {
            let selection = await destinationController.resolveManual(
                city: sheet.manualCity.trimmingCharacters(in: .whitespaces),
                state: sheet.manualState.trimmingCharacters(in: .whitespaces).isEmpty ? nil : sheet.manualState.trimmingCharacters(in: .whitespaces),
                country: sheet.manualCountry.trimmingCharacters(in: .whitespaces),
                postalCode: sheet.manualPostalCode.trimmingCharacters(in: .whitespaces).isEmpty ? nil : sheet.manualPostalCode.trimmingCharacters(in: .whitespaces)
            )
            await applySelectedDestination(selection)
        }
    }

    private func clearDestinationToDefault() {
        Task {
            let fallback = await defaultLocationFallback()
            await destinationController.clearToDefault(fallback)
            applyLocationInternals(fallback)
            uiState.activeLocation = fallback.map { $0.toActiveLocationUi(isDefault: true) }
            uiState.isDestinationSheetOpen = false
            await runFullSearch()
            loadTrendingNearby()
        }
    }

    private func setDestinationAsDefault() {
        guard let uid else { return }
        Task {
            let result = await destinationController.setAsDefault(uid: uid)
            switch result {
            case .success:
                uiState.transientMessage = "Set as your default location."
                uiState.activeLocation?.isDefault = true
            case .failure:
                uiState.destinationSheet.errorMessage = "Couldn't set as default. Try again."
            }
        }
    }

    private func applySelectedDestination(_ selection: LocationSelection) async {
        applyLocationInternals(selection)
        uiState.activeLocation = selection.toActiveLocationUi(isDefault: false)
        uiState.isDestinationSheetOpen = false
        uiState.destinationSheet.isFetchingDeviceLocation = false
        uiState.destinationSheet.showManualEntry = false
        uiState.destinationSheet.errorMessage = nil
        analyticsLogger.logEvent("explore_destination_changed")
        await runFullSearch()
        loadTrendingNearby()
    }
}

private extension LocationSelection {
    func toActiveLocationUi(isDefault: Bool) -> ExploreActiveLocationUi {
        ExploreActiveLocationUi(label: label, source: source, accuracyCategory: accuracyCategory, isDefault: isDefault, geo: geo)
    }
}

private extension PrivateProfile {
    func toLocationSelectionOrNull() -> LocationSelection? {
        guard let geo = homeGeo else { return nil }
        return LocationSelection(
            label: homeLocationLabel ?? homeCity ?? "Your default location",
            geo: geo, geohash: homeGeohash, city: homeCity, state: homeState, country: homeCountry,
            postalCode: nil, timezone: timezone, source: .manual, accuracyCategory: .cityLevel
        )
    }
}
