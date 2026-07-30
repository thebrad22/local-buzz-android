import Foundation

/// Preview-then-accept flow for "Basic Optimization" — nothing is written
/// until `.accept` (`APP_SPEC.md`: explicit Accept/Discard, never silently
/// applied), and `.undo` reverses a just-applied proposal. Mirrors Android's
/// `OptimizeViewModel`. Gemini Itinerary Optimization (preferences/proposal
/// UI) is a separate, not-yet-started future chunk per `IOS_BUILD_PLAN.md`'s
/// Chunk 9a handoff — this screen only ever produces/applies a
/// `BasicItineraryOptimizer` proposal.
@MainActor
final class OptimizeViewModel: ObservableObject {
    @Published private(set) var uiState = OptimizeUiState()

    private let tripId: String
    private let tripRepository: TripRepository
    private let applyOptimizationProposalUseCase: ApplyOptimizationProposalUseCase

    init(tripId: String, dependencies: AppDependencies) {
        self.tripId = tripId
        self.tripRepository = dependencies.tripRepository
        self.applyOptimizationProposalUseCase = ApplyOptimizationProposalUseCase(tripRepository: dependencies.tripRepository)
        load()
    }

    func onAction(_ action: OptimizeUiAction) {
        switch action {
        case .accept: accept()
        case .undo: undo()
        case .retry: load()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func load() {
        uiState.isLoading = true
        uiState.error = nil
        Task {
            guard case .success(let trip) = await tripRepository.getTrip(tripId: tripId) else {
                uiState.isLoading = false
                uiState.error = .notFound
                return
            }
            let items = (await tripRepository.getTripItems(tripId: tripId)).value ?? []
            let proposal = BasicItineraryOptimizer.generateProposal(trip: trip, items: items)
            uiState.isLoading = false
            uiState.trip = trip
            uiState.itemsById = Dictionary(uniqueKeysWithValues: items.map { ($0.id, $0) })
            uiState.proposal = proposal
            uiState.error = nil
        }
    }

    private func accept() {
        guard let proposal = uiState.proposal, !proposal.isEmpty else { return }
        uiState.isApplying = true
        Task {
            let result = await applyOptimizationProposalUseCase.apply(proposal)
            uiState.isApplying = false
            switch result {
            case .success:
                uiState.didApply = true
                uiState.canUndo = true
            case .failure:
                uiState.transientMessage = "Couldn't apply the proposal — try again."
            }
        }
    }

    private func undo() {
        guard let proposal = uiState.proposal else { return }
        uiState.isApplying = true
        Task {
            let result = await applyOptimizationProposalUseCase.undo(proposal)
            uiState.isApplying = false
            switch result {
            case .success:
                uiState.didUndo = true
                uiState.canUndo = false
            case .failure:
                uiState.transientMessage = "Couldn't undo — try again."
            }
        }
    }
}
