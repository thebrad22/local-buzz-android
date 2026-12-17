import Foundation

struct LocationSettingsUiState {
    var isLoading = true
    var isSaving = false
    var defaultLocationLabel: String?
    var searchRadiusMiles = 25
    var locationPermissionState: LocationPermissionState = .notRequested
    var recentLocationLabels: [String] = []
    var isFetchingDeviceLocation = false
    var locationQuery = ""
    var isSearchingLocation = false
    var locationSearchResults: [LocationSelection] = []
    var showManualLocationEntry = false
    var manualCity = ""
    var manualState = ""
    var manualCountry = ""
    var manualPostalCode = ""
    var showClearDefaultConfirmation = false
    var showClearHistoryConfirmation = false
    var errorMessage: String?
    var savedMessage: String?
}

/// Mirrors Android's `LocationSettingsViewModel`. iOS has no separate
/// runtime-permission launcher: `LocationRepository.getCurrentDeviceLocation`
/// triggers the system prompt itself, so "Use current location" calls it
/// directly.
@MainActor
final class LocationSettingsViewModel: ObservableObject {
    @Published private(set) var uiState = LocationSettingsUiState()

    private let uid: String?
    private let userRepository: UserRepository
    private let locationRepository: LocationRepository
    private let accountRepository: AccountRepository
    private var loadedProfile: PrivateProfile?
    private var searchTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        uid = dependencies.authRepository.currentUser()?.uid
        userRepository = dependencies.userRepository
        locationRepository = dependencies.locationRepository
        accountRepository = dependencies.accountRepository
    }

    deinit { searchTask?.cancel() }

    func load() {
        guard let uid else {
            uiState.isLoading = false
            uiState.errorMessage = "Not signed in."
            return
        }
        Task { [weak self] in
            guard let self else { return }
            switch await self.userRepository.getPrivateProfile(uid: uid) {
            case let .success(profile):
                self.loadedProfile = profile
                self.uiState.isLoading = false
                self.uiState.defaultLocationLabel = profile.homeLocationLabel
                self.uiState.searchRadiusMiles = profile.searchRadiusMiles
                self.uiState.recentLocationLabels = profile.recentLocationLabels
                self.uiState.locationPermissionState = self.locationRepository.currentPermissionState()
            case .failure:
                self.uiState.isLoading = false
                self.uiState.errorMessage = "Couldn't load your location settings."
            }
        }
    }

    func onQueryChanged(_ query: String) {
        uiState.locationQuery = query
        searchTask?.cancel()
        if query.trimmingCharacters(in: .whitespaces).isEmpty {
            uiState.locationSearchResults = []
            uiState.isSearchingLocation = false
            return
        }
        searchTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 350_000_000)
            guard let self, !Task.isCancelled else { return }
            self.uiState.isSearchingLocation = true
            let result = await self.locationRepository.searchByQuery(query)
            if Task.isCancelled { return }
            var results: [LocationSelection] = []
            if case let .success(value) = result { results = value }
            self.uiState.isSearchingLocation = false
            self.uiState.locationSearchResults = results
        }
    }

    func useCurrentLocation() {
        uiState.isFetchingDeviceLocation = true
        Task { [weak self] in
            guard let self else { return }
            switch await self.locationRepository.getCurrentDeviceLocation() {
            case let .success(selection):
                self.applyNewDefaultLocation(selection)
            case .permissionDenied:
                self.uiState.isFetchingDeviceLocation = false
                self.uiState.locationPermissionState = .denied
            case .permissionDeniedPermanently:
                self.uiState.isFetchingDeviceLocation = false
                self.uiState.locationPermissionState = .deniedPermanently
            case .servicesDisabled:
                self.uiState.isFetchingDeviceLocation = false
                self.uiState.errorMessage = "Turn on location services to use your current location."
            case .unavailable, .timeout:
                self.uiState.isFetchingDeviceLocation = false
                self.uiState.errorMessage = "Couldn't determine your current location."
            }
        }
    }

    func selectSearchResult(_ selection: LocationSelection) { applyNewDefaultLocation(selection) }
    func showManualEntry() { uiState.showManualLocationEntry = true }
    func setManualCity(_ v: String) { uiState.manualCity = v }
    func setManualState(_ v: String) { uiState.manualState = v }
    func setManualCountry(_ v: String) { uiState.manualCountry = v }
    func setManualPostalCode(_ v: String) { uiState.manualPostalCode = v }

    func submitManualLocation() {
        let s = uiState
        guard !s.manualCity.trimmingCharacters(in: .whitespaces).isEmpty,
              !s.manualCountry.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        Task { [weak self] in
            guard let self else { return }
            let selection = await self.locationRepository.resolveManual(
                city: s.manualCity.trimmingCharacters(in: .whitespaces),
                state: s.manualState.trimmedOrNil,
                country: s.manualCountry.trimmingCharacters(in: .whitespaces),
                postalCode: s.manualPostalCode.trimmedOrNil
            )
            self.applyNewDefaultLocation(selection)
        }
    }

    func requestClearDefault() { uiState.showClearDefaultConfirmation = true }
    func dismissClearDefault() { uiState.showClearDefaultConfirmation = false }
    func requestClearHistory() { uiState.showClearHistoryConfirmation = true }
    func dismissClearHistory() { uiState.showClearHistoryConfirmation = false }
    func errorShown() { uiState.errorMessage = nil }
    func savedMessageShown() { uiState.savedMessage = nil }

    private func applyNewDefaultLocation(_ selection: LocationSelection) {
        guard let uid else { return }
        let current = loadedProfile
        uiState.isSaving = true
        uiState.isFetchingDeviceLocation = false
        uiState.defaultLocationLabel = selection.label
        uiState.locationQuery = ""
        uiState.locationSearchResults = []
        uiState.showManualLocationEntry = false
        let radius = current?.searchRadiusMiles ?? uiState.searchRadiusMiles
        Task { [weak self] in
            guard let self else { return }
            let result = await self.userRepository.updatePrivateProfile(
                uid: uid,
                homeLocationLabel: selection.label,
                homeGeo: selection.geo,
                homeGeohash: selection.geohash,
                homeCity: selection.city,
                homeState: selection.state,
                homeCountry: selection.country,
                timezone: selection.timezone ?? current?.timezone,
                searchRadiusMiles: radius,
                interests: current?.interests ?? [],
                notificationPreferences: current?.notificationPreferences ?? NotificationPreferences(),
                dateOfBirth: current?.dateOfBirth,
                gender: current?.gender
            )
            if case .failure = result {
                self.uiState.isSaving = false
                self.uiState.errorMessage = "Couldn't save your default location."
                return
            }
            self.appendRecentLocation(selection.label)
            self.uiState.isSaving = false
            self.uiState.savedMessage = "Default location updated."
            self.load()
        }
    }

    private func appendRecentLocation(_ label: String) {
        guard let uid else { return }
        let updated = AccountLogic.appendRecent(label, to: uiState.recentLocationLabels)
        uiState.recentLocationLabels = updated
        Task { [accountRepository] in _ = await accountRepository.updateRecentLocationLabels(uid: uid, labels: updated) }
    }

    func updateRadius(_ miles: Int) {
        guard let uid else { return }
        let clamped = AccountLogic.clampRadius(miles)
        uiState.searchRadiusMiles = clamped
        guard let current = loadedProfile else { return }
        Task { [userRepository] in
            _ = await userRepository.updatePrivateProfile(
                uid: uid,
                homeLocationLabel: current.homeLocationLabel,
                homeGeo: current.homeGeo,
                homeGeohash: current.homeGeohash,
                homeCity: current.homeCity,
                homeState: current.homeState,
                homeCountry: current.homeCountry,
                timezone: current.timezone,
                searchRadiusMiles: clamped,
                interests: current.interests,
                notificationPreferences: current.notificationPreferences,
                dateOfBirth: current.dateOfBirth,
                gender: current.gender
            )
        }
    }

    func confirmClearDefault() {
        guard let uid else { return }
        let current = loadedProfile
        uiState.showClearDefaultConfirmation = false
        uiState.defaultLocationLabel = nil
        uiState.isSaving = true
        let radius = current?.searchRadiusMiles ?? uiState.searchRadiusMiles
        Task { [weak self] in
            guard let self else { return }
            _ = await self.userRepository.updatePrivateProfile(
                uid: uid,
                homeLocationLabel: nil, homeGeo: nil, homeGeohash: nil,
                homeCity: nil, homeState: nil, homeCountry: nil,
                timezone: current?.timezone,
                searchRadiusMiles: radius,
                interests: current?.interests ?? [],
                notificationPreferences: current?.notificationPreferences ?? NotificationPreferences(),
                dateOfBirth: current?.dateOfBirth,
                gender: current?.gender
            )
            self.uiState.isSaving = false
            self.load()
        }
    }

    func confirmClearHistory() {
        guard let uid else { return }
        uiState.showClearHistoryConfirmation = false
        uiState.recentLocationLabels = []
        Task { [accountRepository] in _ = await accountRepository.updateRecentLocationLabels(uid: uid, labels: []) }
    }
}
