import Foundation

/// Shared across all 8 step views (see `OnboardingFlowView`), so step data
/// survives Back/Continue navigation within the flow — a single
/// `@StateObject` held by the flow coordinator plays the role Android's
/// nav-graph-scoped Hilt `ViewModel` plays. Mirrors Android's
/// `OnboardingUiState`/`OnboardingViewModel` (`feature/onboarding/OnboardingUiState.kt`
/// + `OnboardingViewModel.kt`).
///
/// **Known simplification** (see chunk log): Android persists an in-progress
/// draft to `OnboardingDraftStore` (DataStore) so the flow survives process
/// death/app restart. No iOS equivalent draft store exists yet — this view
/// model's state is in-memory only for the lifetime of `OnboardingFlowView`,
/// so a force-quit mid-onboarding loses progress (the user simply restarts
/// the flow from Name/Photo; no data is corrupted, this is a UX regression
/// only). Add a persisted draft store here if/when that gap needs closing.
@MainActor
final class OnboardingViewModel: ObservableObject {
    // Step
    @Published var currentStep: OnboardingStep = .namePhoto

    // Step 1 — Name and Photo
    @Published var displayName: String = ""
    @Published var photoLocalURL: URL?
    @Published var photoRemoteURL: String?

    // Step 2 — Location
    @Published var locationSelection: LocationSelection?
    @Published var locationQuery: String = ""
    @Published var locationSearchResults: [LocationSelection] = []
    @Published var isSearchingLocation = false
    @Published var isFetchingDeviceLocation = false
    @Published var locationPermissionState: LocationPermissionState = .notRequested
    @Published var locationErrorMessage: String?
    @Published var manualCity: String = ""
    @Published var manualState: String = ""
    @Published var manualCountry: String = ""
    @Published var manualPostalCode: String = ""
    @Published var showManualLocationEntry = false

    // Step 3 — Search Radius
    @Published var searchRadiusMiles: Int = OnboardingProgress.defaultSearchRadiusMiles

    // Step 4 — Interests
    @Published var selectedInterestIds: Set<String> = []

    // Step 5 — Optional Details
    @Published var dateOfBirth: String = ""
    @Published var gender: GenderOption?
    @Published var customGenderText: String = ""

    // Step 6 — Notifications
    @Published var notificationPreferences = NotificationPreferences()
    @Published var notificationPermissionState: NotificationPermissionState = .notRequested

    // Step 8 — Completion
    @Published var isSaving = false
    @Published var completionError: String?
    @Published var didComplete = false

    @Published var errorMessage: String?

    var isLocationDeferred: Bool { locationSelection?.source == .deferred }

    var canContinue: Bool {
        switch currentStep {
        case .namePhoto: return AuthValidation.isValidDisplayName(displayName)
        case .location: return locationSelection != nil
        case .searchRadius: return OnboardingValidation.isValidSearchRadius(searchRadiusMiles)
        case .interests: return OnboardingValidation.isValidInterestCount(selectedInterestIds)
        case .optionalDetails:
            let dobValid = dateOfBirth.isEmpty || OnboardingValidation.isValidDateOfBirth(dateOfBirth)
            let genderValid = gender != .custom || OnboardingValidation.isValidCustomGenderText(customGenderText)
            return dobValid && genderValid
        case .notifications, .review, .completion: return true
        }
    }

    private let authRepository: AuthRepository
    private let userRepository: UserRepository
    private let locationService: OnboardingLocationService
    private let profileImageUploader: OnboardingProfileImageUploader
    private var searchTask: Task<Void, Never>?

    init(
        authRepository: AuthRepository,
        userRepository: UserRepository,
        locationService: OnboardingLocationService = DefaultOnboardingLocationService(),
        profileImageUploader: OnboardingProfileImageUploader
    ) {
        self.authRepository = authRepository
        self.userRepository = userRepository
        self.locationService = locationService
        self.profileImageUploader = profileImageUploader
        self.locationPermissionState = locationService.currentPermissionState()

        // Idempotent safety net: if the registration/first-Google-or-Apple
        // sign-in provisioning call failed transiently, this guarantees
        // users/{uid} and publicProfiles/{uid} exist before onboarding tries
        // to update them.
        Task { _ = await userRepository.provisionUserIfMissing(displayName: nil) }

        if let fallbackName = authRepository.currentUser()?.displayName, !fallbackName.isEmpty {
            displayName = fallbackName
        }
    }

    // MARK: - Step 1

    func photoSelected(_ url: URL?) {
        photoLocalURL = url
    }

    func photoRemoved() {
        photoLocalURL = nil
        photoRemoteURL = nil
    }

    // MARK: - Step 2

    func locationQueryChanged(_ query: String) {
        locationQuery = query
        searchTask?.cancel()
        guard !query.trimmingCharacters(in: .whitespaces).isEmpty else {
            locationSearchResults = []
            isSearchingLocation = false
            return
        }
        searchTask = Task { [weak self] in
            guard let self else { return }
            try? await Task.sleep(nanoseconds: 400_000_000)
            if Task.isCancelled { return }
            self.isSearchingLocation = true
            let result = await self.locationService.searchByQuery(query)
            if Task.isCancelled { return }
            switch result {
            case let .success(results):
                self.isSearchingLocation = false
                self.locationSearchResults = results
            case let .failure(error):
                self.isSearchingLocation = false
                self.locationErrorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func useCurrentLocationTapped() {
        Task {
            isFetchingDeviceLocation = true
            locationErrorMessage = nil
            let result = await locationService.getCurrentDeviceLocation()
            locationPermissionState = locationService.currentPermissionState()
            isFetchingDeviceLocation = false
            switch result {
            case let .success(selection):
                locationSelection = selection
                locationQuery = selection.label
            case .permissionDenied:
                locationErrorMessage = "Location permission is needed to use your current location."
            case .permissionDeniedPermanently:
                locationErrorMessage = "Location access is turned off for LocalBuzz. Enable it in Settings, or search for your city instead."
            case .servicesDisabled:
                locationErrorMessage = "Turn on location services, or search for your city instead."
            case .unavailable:
                locationErrorMessage = "Couldn't determine your location. Try searching for your city instead."
            case .timeout:
                locationErrorMessage = "That took too long. Try again or search for your city."
            }
        }
    }

    func locationSearchResultSelected(_ selection: LocationSelection) {
        locationSelection = selection
        locationSearchResults = []
        locationQuery = selection.label
    }

    func showManualLocationEntryTapped() {
        showManualLocationEntry = true
    }

    func submitManualLocation() {
        guard !manualCity.isEmpty, !manualCountry.isEmpty else {
            locationErrorMessage = "Enter at least a city and country."
            return
        }
        Task {
            let selection = await locationService.resolveManual(
                city: manualCity.trimmingCharacters(in: .whitespaces),
                state: manualState.trimmingCharacters(in: .whitespaces).isEmpty ? nil : manualState.trimmingCharacters(in: .whitespaces),
                country: manualCountry.trimmingCharacters(in: .whitespaces),
                postalCode: manualPostalCode.trimmingCharacters(in: .whitespaces).isEmpty ? nil : manualPostalCode.trimmingCharacters(in: .whitespaces)
            )
            locationSelection = selection
            showManualLocationEntry = false
            locationQuery = selection.label
        }
    }

    func setLocationLater() {
        locationSelection = LocationSelection(
            label: "Set later", geo: nil, geohash: nil, city: nil, state: nil, country: nil,
            postalCode: nil, timezone: nil, source: .deferred, accuracyCategory: .unknown
        )
        locationQuery = ""
    }

    // MARK: - Step 4

    func toggleInterest(_ id: String) {
        if selectedInterestIds.contains(id) {
            selectedInterestIds.remove(id)
        } else {
            selectedInterestIds.insert(id)
        }
    }

    func selectAllInterests() {
        selectedInterestIds = Set(InterestCategory.allCases.map { $0.rawValue })
    }

    func clearInterests() {
        selectedInterestIds = []
    }

    // MARK: - Navigation

    func moveForward() {
        guard canContinue else { return }
        move(offset: 1)
    }

    func moveBack() {
        move(offset: -1)
    }

    func editStep(_ step: OnboardingStep) {
        currentStep = step
    }

    private func move(offset: Int) {
        let newIndex = (currentStep.rawValue + offset).clamped(to: 0...(OnboardingStep.allCases.count - 1))
        currentStep = OnboardingStep(rawValue: newIndex) ?? currentStep
    }

    func errorMessageShown() {
        errorMessage = nil
        locationErrorMessage = nil
    }

    // MARK: - Completion

    func completeOnboarding() {
        guard let uid = authRepository.currentUser()?.uid else {
            completionError = "You're not signed in."
            return
        }
        guard !isSaving else { return }

        Task {
            isSaving = true
            completionError = nil

            var photoUrl = photoRemoteURL
            if let localURL = photoLocalURL, photoUrl == nil {
                let uploadResult = await profileImageUploader.uploadProfileImage(uid: uid, localImageURL: localURL)
                switch uploadResult {
                case let .success(url):
                    photoUrl = url
                    photoRemoteURL = url
                case let .failure(error):
                    isSaving = false
                    completionError = error.toAuthErrorMessage()
                    return
                }
            }

            let genderValue: String? = {
                guard let gender else { return nil }
                if gender == .custom {
                    let trimmed = customGenderText.trimmingCharacters(in: .whitespaces)
                    return trimmed.isEmpty ? nil : trimmed
                }
                return gender.rawValue
            }()

            let result = await userRepository.completeOnboarding(
                uid: uid,
                displayName: displayName.trimmingCharacters(in: .whitespaces),
                photoUrl: photoUrl,
                homeLocationLabel: locationSelection?.label,
                homeGeo: locationSelection?.geo,
                homeGeohash: locationSelection?.geohash,
                homeCity: locationSelection?.city,
                homeState: locationSelection?.state,
                homeCountry: locationSelection?.country,
                timezone: locationSelection?.timezone,
                searchRadiusMiles: searchRadiusMiles,
                interests: Array(selectedInterestIds),
                notificationPreferences: notificationPreferences,
                dateOfBirth: dateOfBirth.isEmpty ? nil : dateOfBirth,
                gender: genderValue
            )
            switch result {
            case .success:
                isSaving = false
                didComplete = true
            case let .failure(error):
                isSaving = false
                completionError = error.toAuthErrorMessage()
            }
        }
    }
}

private extension Int {
    func clamped(to range: ClosedRange<Int>) -> Int {
        min(max(self, range.lowerBound), range.upperBound)
    }
}
