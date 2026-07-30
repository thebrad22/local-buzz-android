import SwiftUI

/// Explore's own sub-destinations — `NavigationPath`-pushed, all sharing the
/// one `ExploreViewModel` instance `ExploreFlowView` owns. Mirrors Android's
/// `feature.explore.ExploreRoutes`/`exploreScreen(navController)`, adapted to
/// `NavigationStack` (Chunk 1 already flagged the single-shared-`NavHostController`
/// vs. per-tab-`NavigationStack` divergence as a later-chunk reconciliation
/// point — this chunk follows Chunk 4's precedent of a per-tab
/// `NavigationStack` + `NavigationPath` coordinator rather than resolving
/// that divergence itself).
enum ExploreRoute: Hashable {
    case results
    case filters
    case map
    case destination
}

/// Event/Special/Business detail and Report are real (Chunk 7) via
/// `DetailRoute`. Business discovery (Chunk 8) is still a placeholder.
struct ExploreFlowView: View {
    let dependencies: AppDependencies
    @StateObject private var viewModel: ExploreViewModel
    @State private var path = NavigationPath()
    @State private var placeholderMessage: String?

    init(dependencies: AppDependencies) {
        self.dependencies = dependencies
        _viewModel = StateObject(wrappedValue: ExploreViewModel(dependencies: dependencies))
    }

    var body: some View {
        NavigationStack(path: $path) {
            ExploreScreen(
                viewModel: viewModel,
                onNavigateToResults: { path.append(ExploreRoute.results) },
                onNavigateToDestination: { path.append(ExploreRoute.destination) },
                onOpenEvent: openEvent, onOpenSpecial: openSpecial, onOpenBusiness: openBusiness, onOpenReport: openReport
            )
            .navigationDestination(for: ExploreRoute.self) { route in
                switch route {
                case .results:
                    ExploreResultsScreen(
                        viewModel: viewModel,
                        onNavigateToFilters: { path.append(ExploreRoute.filters) },
                        onNavigateToMap: { path.append(ExploreRoute.map) },
                        onOpenEvent: openEvent, onOpenSpecial: openSpecial, onOpenBusiness: openBusiness, onOpenReport: openReport,
                        onDiscoverBusinesses: discoverBusinesses
                    )
                case .filters:
                    ExploreFiltersScreen(
                        appliedFilters: viewModel.uiState.filters,
                        onApply: { viewModel.onAction(.filtersApplied($0)) },
                        onNavigateBack: { path.removeLast() }
                    )
                case .map:
                    ExploreMapScreen(viewModel: viewModel, onOpenEvent: openEvent, onOpenSpecial: openSpecial, onOpenBusiness: openBusiness)
                case .destination:
                    ExploreDestinationScreen(viewModel: viewModel, onNavigateBack: { path.removeLast() })
                }
            }
            .detailDestinations(dependencies: dependencies, path: $path)
        }
        .alert("Coming soon", isPresented: Binding(get: { placeholderMessage != nil }, set: { if !$0 { placeholderMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(placeholderMessage ?? "")
        }
    }

    private func openEvent(_ id: String) {
        viewModel.onAction(.openEvent(id))
        path.append(DetailRoute.event(id: id))
    }

    private func openSpecial(_ id: String) {
        viewModel.onAction(.openSpecial(id))
        path.append(DetailRoute.special(id: id))
    }

    private func openBusiness(_ id: String) {
        viewModel.onAction(.openBusiness(id))
        path.append(DetailRoute.business(id: id))
    }

    private func openReport(_ entityType: String, _ entityId: String) {
        path.append(DetailRoute.report(entityType: entityType, entityId: entityId))
    }

    private func discoverBusinesses() {
        placeholderMessage = "Business discovery is coming in a later update."
    }
}
