import Foundation

/// Backs every screen in this flow (Setup/Results/Detail) — one instance
/// shared across all three, owned by `BusinessDiscoveryFlowView`. Mirrors
/// Android's `BusinessDiscoveryViewModel`. No Firestore write of its own:
/// "claiming" a candidate is a navigation-only action.
///
/// Phase progression is a client-side, elapsed-time heuristic, not real
/// backend progress (same reasoning as the event-discovery view model).
@MainActor
final class BusinessDiscoveryViewModel: ObservableObject {
    @Published private(set) var uiState: BusinessDiscoveryUiState

    private let discoveryRepository: ExternalBusinessDiscoveryRepository
    private var phaseTask: Task<Void, Never>?

    init(destinationLabel: String, destinationGeo: GeoLocation, radiusMiles: Double = 25.0, dependencies: AppDependencies) {
        self.discoveryRepository = dependencies.externalBusinessDiscoveryRepository
        self.uiState = BusinessDiscoveryUiState(
            destinationLabel: destinationLabel, destinationGeo: destinationGeo, radiusMiles: radiusMiles
        )
    }

    func onAction(_ action: BusinessDiscoveryUiAction) {
        switch action {
        case .search: search()
        case .toggleCategory(let category):
            if uiState.selectedCategories.contains(category) { uiState.selectedCategories.remove(category) } else { uiState.selectedCategories.insert(category) }
        case .setRadiusMiles(let value): uiState.radiusMiles = value
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func search() {
        let state = uiState
        guard let destGeo = state.destinationGeo else { return }
        guard state.canSearch, !state.isSearching else { return }

        uiState.searchPhase = .checkingCache
        uiState.searchError = nil

        phaseTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: Self.cachePhaseNanoseconds)
            guard !Task.isCancelled, let self else { return }
            self.advancePhase(.searchingSources)
            try? await Task.sleep(nanoseconds: Self.searchPhaseNanoseconds)
            guard !Task.isCancelled else { return }
            self.advancePhase(.structuringDetails)
            try? await Task.sleep(nanoseconds: Self.structuringPhaseNanoseconds)
            guard !Task.isCancelled else { return }
            self.advancePhase(.validatingResults)
        }

        Task { [weak self] in
            guard let self else { return }
            let request = BusinessDiscoverySearchRequest(
                destinationLabel: state.destinationLabel, destinationGeo: destGeo,
                categories: Array(state.selectedCategories), radiusMiles: state.radiusMiles
            )
            let result = await discoveryRepository.searchBusinesses(request: request)
            phaseTask?.cancel()
            phaseTask = nil

            switch result {
            case .success(let searchResult):
                uiState.searchPhase = nil
                uiState.hasSearched = true
                uiState.resultStatus = searchResult.status
                uiState.resultMessage = searchResult.message
                uiState.candidates = searchResult.candidates
                uiState.quota = searchResult.quota
                uiState.backendAvailable = true
            case .failure(let error):
                uiState.searchPhase = nil
                uiState.hasSearched = true
                uiState.searchError = error
                uiState.candidates = []
            }
        }
    }

    private func advancePhase(_ phase: BusinessDiscoverySearchPhase) {
        if uiState.isSearching { uiState.searchPhase = phase }
    }

    private static let cachePhaseNanoseconds: UInt64 = 600_000_000
    private static let searchPhaseNanoseconds: UInt64 = 1_800_000_000
    private static let structuringPhaseNanoseconds: UInt64 = 1_600_000_000
}
