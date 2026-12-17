import Foundation

struct InterestsUiState {
    var isLoading = true
    var isSaving = false
    var selected: Set<String> = []
    var errorMessage: String?
    var saveSucceeded = false
}

/// Mirrors Android's `InterestsViewModel`.
@MainActor
final class InterestsViewModel: ObservableObject {
    @Published private(set) var uiState = InterestsUiState()

    private let uid: String?
    private let userRepository: UserRepository
    private var loadedProfile: PrivateProfile?
    private var lastKnownGoodSelection: Set<String> = []

    init(dependencies: AppDependencies) {
        uid = dependencies.authRepository.currentUser()?.uid
        userRepository = dependencies.userRepository
    }

    func load() {
        guard loadedProfile == nil, uiState.isLoading else { return }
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
                let known = AccountLogic.allInterestIds
                let selection = Set(profile.interests).intersection(known)
                self.lastKnownGoodSelection = selection
                self.uiState.isLoading = false
                self.uiState.selected = selection
            case .failure:
                self.uiState.isLoading = false
                self.uiState.errorMessage = "Couldn't load your interests."
            }
        }
    }

    func toggle(_ category: InterestCategory) {
        uiState.selected = AccountLogic.toggled(uiState.selected, id: category.rawValue)
    }
    func selectAll() { uiState.selected = AccountLogic.allInterestIds }
    func clearAll() { uiState.selected = [] }
    func errorShown() { uiState.errorMessage = nil }

    func save() {
        guard let uid, let profile = loadedProfile, !uiState.isSaving else { return }
        let selection = uiState.selected
        uiState.isSaving = true
        uiState.errorMessage = nil
        // Stable order: declaration order of `InterestCategory`.
        let ids = InterestCategory.allCases.map(\.rawValue).filter { selection.contains($0) }
        Task { [weak self] in
            guard let self else { return }
            let result = await self.userRepository.updatePrivateProfile(
                uid: uid,
                homeLocationLabel: profile.homeLocationLabel,
                homeGeo: profile.homeGeo,
                homeGeohash: profile.homeGeohash,
                homeCity: profile.homeCity,
                homeState: profile.homeState,
                homeCountry: profile.homeCountry,
                timezone: profile.timezone,
                searchRadiusMiles: profile.searchRadiusMiles,
                interests: ids,
                notificationPreferences: profile.notificationPreferences,
                dateOfBirth: profile.dateOfBirth,
                gender: profile.gender
            )
            switch result {
            case .success:
                self.lastKnownGoodSelection = selection
                self.uiState.isSaving = false
                self.uiState.saveSucceeded = true
            case .failure:
                self.uiState.isSaving = false
                self.uiState.selected = self.lastKnownGoodSelection
                self.uiState.errorMessage = "Couldn't save your interests — restored your previous selection."
            }
        }
    }
}
