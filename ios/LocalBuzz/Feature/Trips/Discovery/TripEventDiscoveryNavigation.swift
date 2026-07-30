import SwiftUI

/// This flow's own sub-destinations, entirely inside
/// `Feature/Trips/Discovery/` — deliberately separate from
/// `TripsRoute`/`TripsNavigation.swift` even though both ultimately serve a
/// conceptual "find events for this trip" journey, mirroring Android's own
/// choice to keep `TripEventDiscoveryRoute` and `TripsRoute` as distinct
/// types (`feature/trips/discovery/INTEGRATION_REQUIREMENTS.md` §1).
enum TripEventDiscoveryRoute: Hashable {
    case filters
    case results
    case detail(candidateId: String)
}

/// One `TripEventDiscoveryViewModel` shared across Setup/Filters/Results/
/// Detail via `@StateObject` at this flow's own root — the same pattern
/// `ExploreFlowView`/`TripsFlowView` already establish for a multi-screen
/// flow sharing one view model instance. Pushed as a single entry onto
/// `TripsFlowView`'s own `NavigationPath` (`TripsRoute.discoverEvents`), so
/// this flow's internal pushes never touch that outer path.
///
/// Navigation to Results is triggered directly from the Setup screen's
/// Search button tap (`onSearchStarted`), not by reactively watching
/// `isSearching` the way Android's `LaunchedEffect(uiState.isSearching)`
/// does — Compose keeps every back-stack entry's composable mounted (and
/// its effects still running) even while covered by a pushed screen, so a
/// state-watching effect on the Setup screen would refire (and double-push)
/// on a retry dispatched from the already-visible Results screen. Calling
/// it once, imperatively, at the one call site that should ever start a
/// fresh navigation avoids that class of bug entirely.
struct TripEventDiscoveryFlowView: View {
    let tripId: String
    let dependencies: AppDependencies
    let onNavigateBack: () -> Void

    @StateObject private var viewModel: TripEventDiscoveryViewModel
    @State private var path = NavigationPath()

    init(tripId: String, dependencies: AppDependencies, onNavigateBack: @escaping () -> Void) {
        self.tripId = tripId
        self.dependencies = dependencies
        self.onNavigateBack = onNavigateBack
        _viewModel = StateObject(wrappedValue: TripEventDiscoveryViewModel(tripId: tripId, dependencies: dependencies))
    }

    var body: some View {
        NavigationStack(path: $path) {
            TripEventDiscoverySearchScreen(
                viewModel: viewModel,
                onNavigateBack: onNavigateBack,
                onOpenFilters: { path.append(TripEventDiscoveryRoute.filters) },
                onSearchStarted: { path.append(TripEventDiscoveryRoute.results) }
            )
            .navigationDestination(for: TripEventDiscoveryRoute.self) { route in
                switch route {
                case .filters:
                    TripEventDiscoveryFiltersScreen(viewModel: viewModel, onNavigateBack: { path.removeLast() })
                case .results:
                    TripEventDiscoveryResultsScreen(
                        viewModel: viewModel,
                        onNavigateBack: { path.removeLast() },
                        onOpenFilters: { path.append(TripEventDiscoveryRoute.filters) },
                        onOpenDetail: { candidateId in path.append(TripEventDiscoveryRoute.detail(candidateId: candidateId)) }
                    )
                case .detail(let candidateId):
                    TripEventDiscoveryDetailScreen(
                        viewModel: viewModel, candidateId: candidateId, onNavigateBack: { path.removeLast() }
                    )
                }
            }
        }
    }
}
