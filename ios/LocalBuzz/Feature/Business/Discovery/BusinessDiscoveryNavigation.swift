import SwiftUI

/// This flow's own sub-destinations, mirroring Android's
/// `BusinessDiscoveryRoute` (Setup is the flow's root, not a route).
enum BusinessDiscoveryRoute: Hashable {
    case results
    case detail(candidateId: String)
}

/// One `BusinessDiscoveryViewModel` shared across Setup/Results/Detail via
/// `@StateObject` at this flow's own root, pushed as a single entry onto the
/// enclosing tab's `NavigationPath` (same pattern as
/// `TripEventDiscoveryFlowView`).
///
/// Navigation to Results fires imperatively from the Setup screen's Search
/// button (`onSearchStarted`) rather than by watching `isSearching`, so a
/// retry dispatched from the already-visible Results screen can't double-push
/// (see `TripEventDiscoveryFlowView`'s doc comment for the Compose-side
/// reason Android's reactive version behaves differently).
///
/// "Claim this business" calls `onClaim` with a prefill the *outer* stack
/// turns into `BusinessManagementRoute.registerPrefilled` — a pure
/// navigation action with no Firestore write.
struct BusinessDiscoveryFlowView: View {
    let onNavigateBack: () -> Void
    let onClaim: (RegisterBusinessPrefill) -> Void

    @StateObject private var viewModel: BusinessDiscoveryViewModel
    @State private var path = NavigationPath()

    init(
        destinationLabel: String, destinationGeo: GeoLocation, dependencies: AppDependencies,
        onNavigateBack: @escaping () -> Void, onClaim: @escaping (RegisterBusinessPrefill) -> Void
    ) {
        self.onNavigateBack = onNavigateBack
        self.onClaim = onClaim
        _viewModel = StateObject(wrappedValue: BusinessDiscoveryViewModel(
            destinationLabel: destinationLabel, destinationGeo: destinationGeo, dependencies: dependencies
        ))
    }

    var body: some View {
        NavigationStack(path: $path) {
            BusinessDiscoverySearchScreen(
                viewModel: viewModel,
                onNavigateBack: onNavigateBack,
                onSearchStarted: { path.append(BusinessDiscoveryRoute.results) }
            )
            .navigationDestination(for: BusinessDiscoveryRoute.self) { route in
                switch route {
                case .results:
                    BusinessDiscoveryResultsScreen(
                        viewModel: viewModel,
                        onNavigateBack: { path.removeLast() },
                        onOpenDetail: { candidateId in path.append(BusinessDiscoveryRoute.detail(candidateId: candidateId)) },
                        onClaim: claim
                    )
                case .detail(let candidateId):
                    BusinessDiscoveryDetailScreen(
                        candidate: viewModel.uiState.candidates.first { $0.candidateId == candidateId },
                        onClaim: claim,
                        onNavigateBack: { path.removeLast() }
                    )
                }
            }
        }
    }

    private func claim(_ candidate: DiscoveredBusinessCandidate) {
        if let prefill = RegisterBusinessPrefill(claiming: candidate) { onClaim(prefill) }
    }
}
