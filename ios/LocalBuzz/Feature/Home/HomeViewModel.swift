import Foundation

/// Home's coordinator view model — combines the section use cases
/// (`LoadHomeFeedUseCase`, `RankHomeContentUseCase`, `HomeLocationController`)
/// rather than owning ranking/time-range/query logic itself, per
/// `APP_SPEC.md`'s "avoid one massive HomeViewModel" guidance. Every
/// repository call funnels through one of those, never Firestore directly.
/// One instance is shared between `HomeScreen` and `HomeSeeAllScreen` (scoped
/// to the Home tab's `NavigationStack`, the SwiftUI equivalent of Android's
/// back-stack-scoped `hiltViewModel(homeEntry)`). Mirrors Android's
/// `feature.home.HomeViewModel`.
@MainActor
final class HomeViewModel: ObservableObject {
    @Published private(set) var uiState: HomeUiState

    private let authRepository: AuthRepository
    private let userRepository: UserRepository
    private let savedItemRepository: SavedItemRepository
    private let reportRepository: ReportRepository
    private let entitlementRepository: EntitlementRepository
    private let homeLocationStore: HomeLocationStore
    private let homeLocationController: HomeLocationController
    private let loadHomeFeedUseCase: LoadHomeFeedUseCase
    private let rankHomeContentUseCase = RankHomeContentUseCase()
    private let analyticsLogger: AnalyticsLogger
    private let locationDiscoveryTrigger: LocationDiscoveryTrigger

    private let uid: String?

    /// The ranked-but-not-yet-displayed remainder of each section — lets
    /// `.loadMore` reveal more of an already-fetched batch without a new
    /// network call (`HOME_FEED.md`'s pagination strategy).
    private var feedCache: HomeFeedCache?
    private var displayLimits: [HomeSection: Int] = [
        .recommended: Self.sectionInitialLimit, .today: Self.sectionInitialLimit, .weekend: Self.sectionInitialLimit,
        .specials: Self.sectionInitialLimit, .newBusinesses: Self.sectionInitialLimit,
    ]

    private var effectiveLocation: LocationSelection?
    private var effectiveZone: TimeZone = .current
    private var cachedProfile: PrivateProfile?
    private var interests: [String] = []
    private var profileRadiusMiles: Int = Self.defaultRadiusMiles
    private var searchTask: Task<Void, Never>?
    private var isRefreshInFlight = false
    private var savedItemsObservationTask: Task<Void, Never>?

    private static let defaultRadiusMiles = 25
    private static let sectionInitialLimit = 10
    private static let sectionPageSize = 10
    private static let maxFetchedPerSection = 60
    private static let newBusinessWindowDays = 60.0
    private static let searchDebounceNanoseconds: UInt64 = 400_000_000
    private static let staleThresholdSeconds: TimeInterval = 6 * 60 * 60

    init(dependencies: AppDependencies) {
        self.authRepository = dependencies.authRepository
        self.userRepository = dependencies.userRepository
        self.savedItemRepository = dependencies.savedItemRepository
        self.reportRepository = dependencies.reportRepository
        self.entitlementRepository = dependencies.entitlementRepository
        self.homeLocationStore = dependencies.homeLocationStore
        self.homeLocationController = HomeLocationController(
            locationRepository: dependencies.locationRepository,
            homeLocationStore: dependencies.homeLocationStore,
            userRepository: dependencies.userRepository
        )
        self.loadHomeFeedUseCase = LoadHomeFeedUseCase(
            eventRepository: dependencies.eventRepository,
            specialRepository: dependencies.specialRepository,
            businessRepository: dependencies.businessRepository
        )
        self.analyticsLogger = dependencies.analyticsLogger
        self.locationDiscoveryTrigger = dependencies.locationDiscoveryTrigger

        let uid = dependencies.authRepository.currentUser()?.uid
        self.uid = uid
        self.uiState = HomeUiState(isSignedIn: uid != nil)

        observeSavedItems()
        Task { await initialize() }
    }

    func onAction(_ action: HomeUiAction) {
        switch action {
        case .refresh: refresh(userInitiated: true)
        case .selectCategory(let chip): selectCategory(chip)

        case .openLocationSelector: openLocationSelector()
        case .dismissLocationSelector: uiState.isLocationSheetOpen = false
        case .useCurrentLocation: useCurrentLocation()
        case .locationPermissionResult(let state): uiState.locationSheet.permissionState = state
        case .searchLocationQueryChanged(let query): onSearchQueryChanged(query)
        case .selectLocation(let selection): selectLocation(selection)
        case .showManualLocationEntry: uiState.locationSheet.showManualEntry = true
        case .manualCityChanged(let value): uiState.locationSheet.manualCity = value
        case .manualStateChanged(let value): uiState.locationSheet.manualState = value
        case .manualCountryChanged(let value): uiState.locationSheet.manualCountry = value
        case .manualPostalCodeChanged(let value): uiState.locationSheet.manualPostalCode = value
        case .submitManualLocation: submitManualLocation()
        case .clearTemporaryLocation: clearTemporaryLocation()
        case .setDefaultLocation: setDefaultLocation()
        case .openRadiusPicker: uiState.locationSheet.showRadiusPicker = true
        case .dismissRadiusPicker: uiState.locationSheet.showRadiusPicker = false
        case .changeRadius(let radiusMiles): changeRadius(radiusMiles)

        case .openEvent: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "event"])
        case .openSpecial: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "special"])
        case .openBusiness: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "business"])
        case .openNotifications: analyticsLogger.logEvent("home_viewed", params: ["surface": "notifications"])

        case .saveItem(let type, let id): saveItem(type, id)
        case .unsaveItem(let type, let id): unsaveItem(type, id)
        case .shareItem(let type, _): analyticsLogger.logEvent("content_shared", params: ["content_type": type.rawValue])
        case .openDirections(let type, _): analyticsLogger.logEvent("directions_opened", params: ["content_type": type.rawValue])

        case .openReportSheet(let entityType, let entityId):
            uiState.reportSheet = ReportSheetUiState(entityType: entityType, entityId: entityId)
        case .dismissReportSheet: uiState.reportSheet = nil
        case .reportReasonSelected(let reason):
            uiState.reportSheet?.selectedReason = reason
            uiState.reportSheet?.errorMessage = nil
        case .reportDetailsChanged(let value): uiState.reportSheet?.details = value
        case .submitReport: submitReport()

        case .loadMore(let section): loadMore(section)
        case .retrySection(let section): retrySection(section)

        case .errorMessageShown: uiState.errorMessage = nil
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    // MARK: Initial load / refresh

    private func initialize() async {
        let profile: PrivateProfile?
        if let uid {
            profile = (await userRepository.getPrivateProfile(uid: uid)).value
        } else {
            profile = nil
        }
        cachedProfile = profile
        interests = profile?.interests ?? []
        profileRadiusMiles = profile?.searchRadiusMiles ?? Self.defaultRadiusMiles

        let storedChipId = await homeLocationStore.loadSelectedCategoryChipId()
        let storedRadius = await homeLocationStore.loadActiveRadiusMiles()
        let storedLocation = await homeLocationStore.loadActiveLocation()
        let storedLastRefresh = await homeLocationStore.loadLastSuccessfulRefreshEpochSeconds()

        let resolvedLocation = storedLocation ?? profile?.toLocationSelectionOrNull()
        applyLocationInternals(resolvedLocation)

        let radius = min(max(storedRadius ?? profileRadiusMiles, HomeLocationController.minRadiusMiles), HomeLocationController.maxRadiusMiles)
        let chip = HomeCategoryChip.fromId(storedChipId)
        let isDefault = storedLocation == nil && resolvedLocation != nil

        uiState.activeLocation = resolvedLocation?.toActiveLocationUi(isDefault: isDefault)
        uiState.activeRadiusMiles = radius
        uiState.selectedCategory = chip
        uiState.lastSuccessfulRefresh = storedLastRefresh.map { Date(timeIntervalSince1970: $0) }

        refresh(userInitiated: false)
    }

    private func refresh(userInitiated: Bool) {
        guard !isRefreshInFlight else { return }
        isRefreshInFlight = true
        Task {
            guard let geo = effectiveLocation?.geo else {
                uiState.isInitialLoading = false
                uiState.isRefreshing = false
                uiState.recommended = .empty
                uiState.today = .empty
                uiState.weekend = .empty
                uiState.specials = .empty
                uiState.newBusinesses = .empty
                isRefreshInFlight = false
                return
            }

            uiState.isRefreshing = true
            if uiState.offlineState != .offlineCached, uiState.offlineState != .offlineNoCache {
                uiState.offlineState = .onlineRefreshing
            }
            for section in HomeSection.allCases { displayLimits[section] = Self.sectionInitialLimit }

            let isProActive = (await entitlementRepository.currentStatus()).isProActive
            let bundle = await loadHomeFeedUseCase(
                center: geo, radiusMiles: Double(uiState.activeRadiusMiles), categoryChip: uiState.selectedCategory,
                limit: Self.maxFetchedPerSection
            )
            await applyBundle(bundle, isProActive: isProActive)

            if userInitiated { analyticsLogger.logEvent("home_refreshed") }
            isRefreshInFlight = false
        }
    }

    private func applyBundle(_ bundle: HomeFeedBundle, isProActive: Bool) async {
        let hadDataBefore = feedCache != nil
        let now = Date()
        let chip = uiState.selectedCategory
        let radius = Double(uiState.activeRadiusMiles)
        let interestSet = Set(interests)

        let eventsPage = bundle.events.value
        let specialsPage = bundle.specials.value
        let businessesPage = bundle.businesses.value

        let eventMatches = eventsPage?.matches ?? []
        let specialMatches = specialsPage?.matches ?? []
        let businessMatches = businessesPage?.matches ?? []

        // Best-effort business name/verification join for specials — Special
        // has no embedded business name (see `FeedItem.SpecialItem`'s doc
        // comment); only covers businesses that also matched this same
        // refresh's nearby-businesses query.
        var businessSummaryById: [String: (name: String, verified: Bool)] = [:]
        for match in businessMatches {
            businessSummaryById[match.item.id] = (match.item.name, match.item.verificationStatus == .verified)
        }

        // Nearby Specials: published isn't enough on its own — also must be
        // within its validity window (Firestore can't combine that range
        // filter with the geohash range server-side; see `HOME_FEED.md`).
        let activeSpecialMatches = specialMatches.filter { $0.item.startsAt <= now && $0.item.expiresAt > now }

        // "New on LocalBuzz" — created within the last 60 days.
        let newBusinessMatches = businessMatches.filter { match in
            guard let createdAt = match.item.createdAt else { return false }
            return now.timeIntervalSince(createdAt) / 86400.0 <= Self.newBusinessWindowDays
        }

        let next5DaysRange = HomeDateRanges.next5DaysRange(now: now, zone: effectiveZone)
        let weekendRange = HomeDateRanges.weekendRange(now: now, zone: effectiveZone)
        let todayEventMatches = eventMatches.filter { match in
            let zone = HomeDateRanges.zoneForEvent(eventTimezone: match.item.timezone, fallbackZone: effectiveZone)
            return HomeDateRanges.overlaps(startAt: match.item.startAt, endAt: match.item.endAt, zone: zone, rangeStart: next5DaysRange.lowerBound, rangeEnd: next5DaysRange.upperBound)
        }
        let weekendEventMatches = eventMatches.filter { match in
            let zone = HomeDateRanges.zoneForEvent(eventTimezone: match.item.timezone, fallbackZone: effectiveZone)
            return HomeDateRanges.overlaps(startAt: match.item.startAt, endAt: match.item.endAt, zone: zone, rangeStart: weekendRange.lowerBound, rangeEnd: weekendRange.upperBound)
        }

        var recommendedCandidates: [FeedItem] = []
        if chip.includeEventsInRecommended {
            recommendedCandidates.append(contentsOf: eventMatches.map { .event(.init(event: $0.item, distanceMiles: $0.distanceMiles, sponsored: $0.item.sponsored)) })
        }
        if chip.includeSpecialsInRecommended {
            recommendedCandidates.append(contentsOf: activeSpecialMatches.map { match in
                let summary = businessSummaryById[match.item.businessId]
                return .special(.init(special: match.item, distanceMiles: match.distanceMiles, sponsored: match.item.sponsored, businessName: summary?.name, isBusinessVerified: summary?.verified ?? false))
            })
        }
        if chip.includeBusinessesInRecommended {
            recommendedCandidates.append(contentsOf: businessMatches.map { .business(.init(business: $0.item, distanceMiles: $0.distanceMiles)) })
        }

        let rankedRecommended = rankHomeContentUseCase(
            items: recommendedCandidates, radiusMiles: radius, now: now, selectedInterestIds: interestSet, isProActive: isProActive, limit: Self.maxFetchedPerSection
        )
        let rankedToday = rankHomeContentUseCase(
            items: todayEventMatches.map { .event(.init(event: $0.item, distanceMiles: $0.distanceMiles, sponsored: $0.item.sponsored)) },
            radiusMiles: radius, now: now, selectedInterestIds: interestSet, isProActive: isProActive, limit: Self.maxFetchedPerSection
        )
        let rankedWeekend = rankHomeContentUseCase(
            items: weekendEventMatches.map { .event(.init(event: $0.item, distanceMiles: $0.distanceMiles, sponsored: $0.item.sponsored)) },
            radiusMiles: radius, now: now, selectedInterestIds: interestSet, isProActive: isProActive, limit: Self.maxFetchedPerSection
        )
        let rankedSpecials = rankHomeContentUseCase(
            items: activeSpecialMatches.map { match in
                let summary = businessSummaryById[match.item.businessId]
                return .special(.init(special: match.item, distanceMiles: match.distanceMiles, sponsored: match.item.sponsored, businessName: summary?.name, isBusinessVerified: summary?.verified ?? false))
            },
            radiusMiles: radius, now: now, selectedInterestIds: interestSet, isProActive: isProActive, limit: Self.maxFetchedPerSection
        )
        let rankedNewBusinesses = rankHomeContentUseCase(
            items: newBusinessMatches.map { .business(.init(business: $0.item, distanceMiles: $0.distanceMiles)) },
            radiusMiles: radius, now: now, selectedInterestIds: interestSet, isProActive: isProActive, limit: Self.maxFetchedPerSection
        )

        feedCache = HomeFeedCache(recommended: rankedRecommended, today: rankedToday, weekend: rankedWeekend, specials: rankedSpecials, newBusinesses: rankedNewBusinesses)

        let anySuccess = eventsPage != nil || specialsPage != nil || businessesPage != nil
        let anyFromCache = [eventsPage?.isFromCache, specialsPage?.isFromCache, businessesPage?.isFromCache].compactMap { $0 }.contains(true)
        let firstFailure = bundle.events.error ?? bundle.specials.error ?? bundle.businesses.error

        let previous = uiState
        let newRecommended = singleSourceSectionState(
            succeeded: anySuccess, failure: firstFailure, hidden: false, rankedItems: rankedRecommended,
            previous: previous.recommended, displayLimit: displayLimits[.recommended] ?? Self.sectionInitialLimit
        )
        let newToday = singleSourceSectionState(
            succeeded: eventsPage != nil, failure: bundle.events.error, hidden: chip.hidesTodayWeekendSections,
            rankedItems: rankedToday, previous: previous.today, displayLimit: displayLimits[.today] ?? Self.sectionInitialLimit
        )
        let newWeekend = singleSourceSectionState(
            succeeded: eventsPage != nil, failure: bundle.events.error, hidden: chip.hidesTodayWeekendSections,
            rankedItems: rankedWeekend, previous: previous.weekend, displayLimit: displayLimits[.weekend] ?? Self.sectionInitialLimit
        )
        let newSpecials = singleSourceSectionState(
            succeeded: specialsPage != nil, failure: bundle.specials.error, hidden: chip.hidesSpecialsSection,
            rankedItems: rankedSpecials, previous: previous.specials, displayLimit: displayLimits[.specials] ?? Self.sectionInitialLimit
        )
        let newNewBusinesses = singleSourceSectionState(
            succeeded: businessesPage != nil, failure: bundle.businesses.error, hidden: chip.hidesNewBusinessesSection,
            rankedItems: rankedNewBusinesses, previous: previous.newBusinesses, displayLimit: displayLimits[.newBusinesses] ?? Self.sectionInitialLimit
        )

        let offlineState: HomeOfflineState
        if !anySuccess, hadDataBefore {
            offlineState = .offlineCached
        } else if !anySuccess {
            offlineState = .offlineNoCache
        } else if anyFromCache {
            offlineState = .offlineCached
        } else {
            let lastRefresh = anySuccess ? now : previous.lastSuccessfulRefresh
            if let lastRefresh, now.timeIntervalSince(lastRefresh) > Self.staleThresholdSeconds {
                offlineState = .stale
            } else {
                offlineState = .onlineFresh
            }
        }

        uiState.isInitialLoading = false
        uiState.isRefreshing = false
        uiState.recommended = newRecommended
        uiState.today = newToday
        uiState.weekend = newWeekend
        uiState.specials = newSpecials
        uiState.newBusinesses = newNewBusinesses
        uiState.offlineState = offlineState
        uiState.lastSuccessfulRefresh = anySuccess ? now : previous.lastSuccessfulRefresh
        uiState.errorMessage = (!anySuccess && !hadDataBefore)
            ? (firstFailure?.toHomeErrorMessage() ?? "Couldn't load your feed. Check your connection and try again.")
            : nil

        if anySuccess {
            await homeLocationStore.saveLastSuccessfulRefreshEpochSeconds(now.timeIntervalSince1970)
        }
    }

    private func singleSourceSectionState(
        succeeded: Bool,
        failure: DomainError?,
        hidden: Bool,
        rankedItems: [FeedItem],
        previous: SectionUiState<FeedItem>,
        displayLimit: Int
    ) -> SectionUiState<FeedItem> {
        if hidden { return .empty }
        if succeeded { return .fromItems(Array(rankedItems.prefix(displayLimit)), hasMore: rankedItems.count > displayLimit) }
        let hasPreviousContent: Bool
        if case .content(let items, _) = previous, !items.isEmpty { hasPreviousContent = true } else { hasPreviousContent = false }
        return hasPreviousContent ? previous : .error(failure ?? .unknown(message: nil))
    }

    private func loadMore(_ section: HomeSection) {
        guard let cache = feedCache else { return }
        let newLimit = (displayLimits[section] ?? Self.sectionInitialLimit) + Self.sectionPageSize
        displayLimits[section] = newLimit
        switch section {
        case .recommended: uiState.recommended = .fromItems(Array(cache.recommended.prefix(newLimit)), hasMore: cache.recommended.count > newLimit)
        case .today: uiState.today = .fromItems(Array(cache.today.prefix(newLimit)), hasMore: cache.today.count > newLimit)
        case .weekend: uiState.weekend = .fromItems(Array(cache.weekend.prefix(newLimit)), hasMore: cache.weekend.count > newLimit)
        case .specials: uiState.specials = .fromItems(Array(cache.specials.prefix(newLimit)), hasMore: cache.specials.count > newLimit)
        case .newBusinesses: uiState.newBusinesses = .fromItems(Array(cache.newBusinesses.prefix(newLimit)), hasMore: cache.newBusinesses.count > newLimit)
        }
    }

    /// All three collections are fetched together in one `HomeFeedBundle`
    /// call, so there is no independent per-collection retry path yet — this
    /// re-runs the same full refresh (`HOME_FEED.md`'s documented
    /// simplification for this chunk).
    private func retrySection(_ section: HomeSection) {
        refresh(userInitiated: false)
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
            case .success: analyticsLogger.logEvent("content_saved", params: ["content_type": entityType.rawValue])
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

    // MARK: Reporting

    private func submitReport() {
        guard let sheet = uiState.reportSheet, !sheet.isSubmitting, !sheet.didSubmit else { return }
        guard let reason = sheet.selectedReason else {
            uiState.reportSheet?.errorMessage = "Choose a reason."
            return
        }
        guard let uid else {
            uiState.reportSheet?.errorMessage = "Sign in to submit a report."
            return
        }
        Task {
            uiState.reportSheet?.isSubmitting = true
            uiState.reportSheet?.errorMessage = nil
            let details = sheet.details.trimmingCharacters(in: .whitespacesAndNewlines)
            let result = await reportRepository.createReport(
                reporterUid: uid, entityType: sheet.entityType, entityId: sheet.entityId, reason: reason,
                details: details.isEmpty ? nil : details
            )
            guard uiState.reportSheet != nil else { return }
            switch result {
            case .success:
                uiState.reportSheet?.isSubmitting = false
                uiState.reportSheet?.didSubmit = true
            case .failure:
                uiState.reportSheet?.isSubmitting = false
                uiState.reportSheet?.errorMessage = "Couldn't submit your report. Try again."
            }
        }
    }

    // MARK: Location selector

    private func openLocationSelector() {
        Task {
            let recents = await homeLocationController.recentLocations()
            uiState.isLocationSheetOpen = true
            uiState.locationSheet.recentLocations = recents
            uiState.locationSheet.radiusMiles = uiState.activeRadiusMiles
            uiState.locationSheet.isCurrentLocationDefault = uiState.activeLocation?.isDefault ?? false
            uiState.locationSheet.errorMessage = nil
        }
    }

    private func useCurrentLocation() {
        Task {
            uiState.locationSheet.isFetchingDeviceLocation = true
            uiState.locationSheet.errorMessage = nil
            switch await homeLocationController.useCurrentLocation() {
            case .selected(let selection): await applySelectedLocation(selection)
            case .permissionDenied: setLocationSheetError("Location permission is needed to use your current location.")
            case .permissionDeniedPermanently:
                setLocationSheetError("Location access is turned off for LocalBuzz. Enable it in Settings, or search for your city instead.")
            case .servicesDisabled: setLocationSheetError("Turn on location services, or search for your city instead.")
            case .unavailable: setLocationSheetError("Couldn't determine your location. Try searching for your city instead.")
            case .timeout: setLocationSheetError("That took too long. Try again or search for your city.")
            }
        }
    }

    private func setLocationSheetError(_ message: String) {
        uiState.locationSheet.isFetchingDeviceLocation = false
        uiState.locationSheet.errorMessage = message
    }

    private func onSearchQueryChanged(_ query: String) {
        uiState.locationSheet.searchQuery = query
        searchTask?.cancel()
        guard !query.trimmingCharacters(in: .whitespaces).isEmpty else {
            uiState.locationSheet.searchResults = []
            uiState.locationSheet.isSearching = false
            return
        }
        searchTask = Task { [weak self] in
            guard let self else { return }
            try? await Task.sleep(nanoseconds: Self.searchDebounceNanoseconds)
            if Task.isCancelled { return }
            self.uiState.locationSheet.isSearching = true
            let result = await self.homeLocationController.search(query)
            if Task.isCancelled { return }
            switch result {
            case .success(let selections):
                self.uiState.locationSheet.isSearching = false
                self.uiState.locationSheet.searchResults = selections
            case .failure(let error):
                self.uiState.locationSheet.isSearching = false
                self.uiState.locationSheet.errorMessage = error.toHomeErrorMessage()
            }
        }
    }

    private func selectLocation(_ selection: LocationSelection) {
        Task {
            await homeLocationController.selectLocation(selection)
            await applySelectedLocation(selection)
        }
    }

    private func submitManualLocation() {
        let sheet = uiState.locationSheet
        guard !sheet.manualCity.trimmingCharacters(in: .whitespaces).isEmpty,
              !sheet.manualCountry.trimmingCharacters(in: .whitespaces).isEmpty else {
            uiState.locationSheet.errorMessage = "Enter at least a city and country."
            return
        }
        Task {
            let selection = await homeLocationController.resolveManual(
                city: sheet.manualCity.trimmingCharacters(in: .whitespaces),
                state: sheet.manualState.trimmingCharacters(in: .whitespaces).isEmpty ? nil : sheet.manualState.trimmingCharacters(in: .whitespaces),
                country: sheet.manualCountry.trimmingCharacters(in: .whitespaces),
                postalCode: sheet.manualPostalCode.trimmingCharacters(in: .whitespaces).isEmpty ? nil : sheet.manualPostalCode.trimmingCharacters(in: .whitespaces)
            )
            await applySelectedLocation(selection)
        }
    }

    private func clearTemporaryLocation() {
        Task {
            await homeLocationController.clearTemporaryLocation()
            let fallback = cachedProfile?.toLocationSelectionOrNull()
            if let fallback {
                applyLocationInternals(fallback)
                uiState.activeLocation = fallback.toActiveLocationUi(isDefault: true)
            } else {
                applyLocationInternals(nil)
                uiState.activeLocation = nil
            }
            uiState.isLocationSheetOpen = false
            refresh(userInitiated: false)
        }
    }

    private func setDefaultLocation() {
        guard let uid, let location = effectiveLocation else { return }
        Task {
            let result = await homeLocationController.setAsDefault(uid: uid, selection: location, radiusMiles: uiState.activeRadiusMiles)
            switch result {
            case .success:
                uiState.transientMessage = "Set as your default location."
                uiState.activeLocation?.isDefault = true
                uiState.locationSheet.isCurrentLocationDefault = true
            case .failure(let error):
                uiState.locationSheet.errorMessage = error.toHomeErrorMessage()
            }
        }
    }

    private func applySelectedLocation(_ selection: LocationSelection) async {
        applyLocationInternals(selection)
        uiState.activeLocation = selection.toActiveLocationUi(isDefault: false)
        uiState.isLocationSheetOpen = false
        uiState.locationSheet.isFetchingDeviceLocation = false
        uiState.locationSheet.showManualEntry = false
        uiState.locationSheet.errorMessage = nil
        analyticsLogger.logEvent("home_location_changed")
        refresh(userInitiated: false)
    }

    private func applyLocationInternals(_ selection: LocationSelection?) {
        effectiveLocation = selection
        effectiveZone = selection?.timezone.flatMap(TimeZone.init(identifier:)) ?? .current
        uiState.activeTimeZone = effectiveZone
        triggerWeeklyDiscoveryIfNeeded(selection)
    }

    /// Fire-and-forget — never awaited, never lets a slow/failed Gemini call
    /// delay or fail the location-open flow that reaches here.
    private func triggerWeeklyDiscoveryIfNeeded(_ selection: LocationSelection?) {
        guard let geo = selection?.geo, let label = selection?.label else { return }
        Task { await locationDiscoveryTrigger.maybeTriggerWeeklyDiscovery(destinationLabel: label, geo: geo) }
    }

    private func changeRadius(_ radiusMiles: Int) {
        let clamped = min(max(radiusMiles, HomeLocationController.minRadiusMiles), HomeLocationController.maxRadiusMiles)
        Task {
            await homeLocationController.changeRadius(clamped)
            uiState.activeRadiusMiles = clamped
            uiState.locationSheet.radiusMiles = clamped
            uiState.locationSheet.showRadiusPicker = false
            analyticsLogger.logEvent("home_radius_changed")
            refresh(userInitiated: false)
        }
    }

    private func selectCategory(_ chip: HomeCategoryChip) {
        guard chip != uiState.selectedCategory else { return }
        Task {
            await homeLocationStore.saveSelectedCategoryChipId(chip.id)
            uiState.selectedCategory = chip
            analyticsLogger.logEvent("home_category_selected", params: ["category": chip.id])
            refresh(userInitiated: false)
        }
    }

    private struct HomeFeedCache {
        let recommended: [FeedItem]
        let today: [FeedItem]
        let weekend: [FeedItem]
        let specials: [FeedItem]
        let newBusinesses: [FeedItem]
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

private extension LocationSelection {
    func toActiveLocationUi(isDefault: Bool) -> ActiveLocationUi {
        ActiveLocationUi(label: label, source: source, accuracyCategory: accuracyCategory, isDefault: isDefault)
    }
}
