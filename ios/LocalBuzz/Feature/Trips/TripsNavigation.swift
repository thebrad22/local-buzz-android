import SwiftUI

/// Trips' own sub-destinations — `NavigationPath`-pushed. Mirrors Android's
/// `feature.trips.TripsRoutes`/`tripsGraph(navController, onOpenEvent)`,
/// adapted to `NavigationStack` per the per-tab-stack precedent Chunks 4/6
/// established (`ExploreNavigation.swift`).
enum TripsRoute: Hashable {
    case create
    case detail(tripId: String)
    case edit(tripId: String)
    case itemCreate(tripId: String)
    case itemEdit(tripId: String, itemId: String)
    case map(tripId: String)
    /// Saved + nearby-published **LocalBuzz** events list (`AddEventScreen`)
    /// — kept as a separate, still-useful entry point per Chunk 10b's
    /// integration decision (`feature/trips/discovery/INTEGRATION_REQUIREMENTS.md`
    /// §1's "Recommended" option). `TripDetailScreen`'s "Find Events" button
    /// now points at `.discoverEvents` instead; this one is reachable via
    /// "Add LocalBuzz Event."
    case addLocalBuzzEvent(tripId: String)
    /// The real, source-backed Gemini discovery flow (Chunk 10b) — its own
    /// self-contained `TripEventDiscoveryFlowView` with its own internal
    /// `NavigationPath`, pushed as a single entry here.
    case discoverEvents(tripId: String)
    case optimize(tripId: String)
}

/// Tapping through to a LocalBuzz event from "Add LocalBuzz Event" opens the
/// real Event detail (Chunk 7) via `DetailRoute`.
struct TripsFlowView: View {
    let dependencies: AppDependencies
    @StateObject private var viewModel: TripsViewModel
    @State private var path = NavigationPath()
    @State private var placeholderMessage: String?

    init(dependencies: AppDependencies) {
        self.dependencies = dependencies
        _viewModel = StateObject(wrappedValue: TripsViewModel(dependencies: dependencies))
    }

    var body: some View {
        NavigationStack(path: $path) {
            TripsScreen(
                viewModel: viewModel,
                onCreateTrip: { path.append(TripsRoute.create) },
                onOpenTrip: { tripId in path.append(TripsRoute.detail(tripId: tripId)) }
            )
            .navigationDestination(for: TripsRoute.self) { route in
                destination(for: route)
            }
            .detailDestinations(dependencies: dependencies, path: $path)
        }
        .onReceive(dependencies.notificationRouter.$pendingTripId.compactMap { $0 }) { tripId in
            path.append(TripsRoute.detail(tripId: tripId))
            dependencies.notificationRouter.consumeTrip()
        }
        .alert("Coming soon", isPresented: Binding(get: { placeholderMessage != nil }, set: { if !$0 { placeholderMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(placeholderMessage ?? "")
        }
    }

    @ViewBuilder
    private func destination(for route: TripsRoute) -> some View {
        switch route {
        case .create:
            CreateTripScreen(
                viewModel: CreateTripViewModel(dependencies: dependencies),
                onNavigateBack: { path.removeLast() },
                onTripCreated: { tripId in
                    path.removeLast()
                    path.append(TripsRoute.detail(tripId: tripId))
                }
            )
        case .detail(let tripId):
            TripDetailScreen(
                viewModel: TripDetailViewModel(tripId: tripId, dependencies: dependencies),
                onNavigateBack: { path.removeLast() },
                onEditTrip: { path.append(TripsRoute.edit(tripId: tripId)) },
                onOpenMap: { path.append(TripsRoute.map(tripId: tripId)) },
                onFindEvents: { path.append(TripsRoute.discoverEvents(tripId: tripId)) },
                onAddLocalBuzzEvent: { path.append(TripsRoute.addLocalBuzzEvent(tripId: tripId)) },
                onOptimize: { path.append(TripsRoute.optimize(tripId: tripId)) },
                onAddItem: { path.append(TripsRoute.itemCreate(tripId: tripId)) },
                onEditItem: { itemId in path.append(TripsRoute.itemEdit(tripId: tripId, itemId: itemId)) }
            )
        case .edit(let tripId):
            EditTripScreen(
                viewModel: EditTripViewModel(tripId: tripId, dependencies: dependencies),
                onNavigateBack: { path.removeLast() },
                onSaved: { path.removeLast() },
                onDeleted: { path = NavigationPath() }
            )
        case .itemCreate(let tripId):
            ItemEditorScreen(
                viewModel: ItemEditorViewModel(tripId: tripId, itemId: nil, dependencies: dependencies),
                onNavigateBack: { path.removeLast() },
                onSaved: { path.removeLast() },
                onDeleted: { path.removeLast() }
            )
        case .itemEdit(let tripId, let itemId):
            ItemEditorScreen(
                viewModel: ItemEditorViewModel(tripId: tripId, itemId: itemId, dependencies: dependencies),
                onNavigateBack: { path.removeLast() },
                onSaved: { path.removeLast() },
                onDeleted: { path.removeLast() }
            )
        case .addLocalBuzzEvent(let tripId):
            AddEventScreen(
                viewModel: AddEventViewModel(tripId: tripId, dependencies: dependencies),
                onNavigateBack: { path.removeLast() },
                onOpenEvent: { path.append(DetailRoute.event(id: $0)) }
            )
        case .discoverEvents(let tripId):
            TripEventDiscoveryFlowView(tripId: tripId, dependencies: dependencies, onNavigateBack: { path.removeLast() })
        case .map(let tripId):
            TripMapScreen(viewModel: TripMapViewModel(tripId: tripId, dependencies: dependencies), onNavigateBack: { path.removeLast() })
        case .optimize(let tripId):
            OptimizeScreen(viewModel: OptimizeViewModel(tripId: tripId, dependencies: dependencies), onNavigateBack: { path.removeLast() })
        }
    }
}
