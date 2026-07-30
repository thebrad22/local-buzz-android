import SwiftUI

/// Shared detail destinations — Android registers Event/Special/Business
/// detail, Report and Saved Items directly on `MainScreen`'s single flat
/// `NavHost`, reachable from every tab (`EventDetailNavigation.kt`). iOS has
/// one `NavigationStack` per tab (`HomeFlowView`/`ExploreFlowView`/
/// `TripsFlowView`), so each stack registers the same `DetailRoute` set via
/// `detailDestinations(...)` below and pushes onto its own `NavigationPath`.
enum DetailRoute: Hashable {
    case event(id: String)
    case special(id: String)
    case business(id: String)
    case report(entityType: String, entityId: String)
    case saved
}

extension View {
    /// Registers the shared detail/report/saved destinations on the enclosing
    /// `NavigationStack`. `path` is that stack's own `NavigationPath`.
    func detailDestinations(dependencies: AppDependencies, path: Binding<NavigationPath>) -> some View {
        navigationDestination(for: DetailRoute.self) { route in
            DetailDestinationView(route: route, dependencies: dependencies, path: path)
        }
    }
}

private struct DetailDestinationView: View {
    let route: DetailRoute
    let dependencies: AppDependencies
    @Binding var path: NavigationPath

    var body: some View {
        switch route {
        case .event(let id):
            EventDetailContainer(eventId: id, dependencies: dependencies, path: $path)
        case .special(let id):
            SpecialDetailContainer(specialId: id, dependencies: dependencies, path: $path)
        case .business(let id):
            BusinessDetailContainer(businessId: id, dependencies: dependencies, path: $path)
        case .report(let entityType, let entityId):
            ReportContainer(entityType: entityType, entityId: entityId, dependencies: dependencies, path: $path)
        case .saved:
            SavedItemsContainer(dependencies: dependencies, path: $path)
        }
    }
}

// Each container owns its ViewModel via `@StateObject`, so the ViewModel is
// created once per pushed stack entry (not on every parent re-render) — also
// what gives Saved Items its "fresh view model per navigation, so no stale
// state survives sign-out" guarantee (`DETAIL_SCREENS.md`).

private struct EventDetailContainer: View {
    @StateObject private var viewModel: EventDetailViewModel
    @Binding var path: NavigationPath

    init(eventId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: EventDetailViewModel(eventId: eventId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        EventDetailScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onOpenBusiness: { path.append(DetailRoute.business(id: $0)) },
            onOpenEvent: { path.append(DetailRoute.event(id: $0)) }
        )
    }
}

private struct SpecialDetailContainer: View {
    @StateObject private var viewModel: SpecialDetailViewModel
    @Binding var path: NavigationPath

    init(specialId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: SpecialDetailViewModel(specialId: specialId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        SpecialDetailScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onOpenBusiness: { path.append(DetailRoute.business(id: $0)) },
            onOpenSpecial: { path.append(DetailRoute.special(id: $0)) }
        )
    }
}

private struct BusinessDetailContainer: View {
    @StateObject private var viewModel: BusinessDetailViewModel
    @Binding var path: NavigationPath

    init(businessId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: BusinessDetailViewModel(businessId: businessId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        BusinessDetailScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onOpenEvent: { path.append(DetailRoute.event(id: $0)) },
            onOpenSpecial: { path.append(DetailRoute.special(id: $0)) }
        )
    }
}

private struct ReportContainer: View {
    @StateObject private var viewModel: ReportViewModel
    @Binding var path: NavigationPath

    init(entityType: String, entityId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: ReportViewModel(entityTypeValue: entityType, entityId: entityId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        ReportScreen(viewModel: viewModel, onNavigateBack: { path.removeLast() })
    }
}

private struct SavedItemsContainer: View {
    @StateObject private var viewModel: SavedViewModel
    @Binding var path: NavigationPath

    init(dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: SavedViewModel(dependencies: dependencies))
        _path = path
    }

    var body: some View {
        SavedItemsScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onOpenEvent: { path.append(DetailRoute.event(id: $0)) },
            onOpenSpecial: { path.append(DetailRoute.special(id: $0)) },
            onOpenBusiness: { path.append(DetailRoute.business(id: $0)) }
        )
    }
}
