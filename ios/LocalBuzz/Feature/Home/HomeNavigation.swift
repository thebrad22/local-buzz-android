import SwiftUI

/// Home's own sub-destinations — `NavigationPath`-pushed, all sharing the one
/// `HomeViewModel` instance `HomeFlowView` owns, the same per-tab
/// `NavigationStack` + `NavigationPath` coordinator pattern Chunk 4's
/// `AuthFlowView`/`OnboardingFlowView` and Chunk 6's `ExploreFlowView`
/// established. Mirrors Android's `feature.home.homeScreen(navController)`.
enum HomeRoute: Hashable {
    case seeAll(HomeSection)
}

/// Event/Special/Business detail are real (Chunk 7) via `DetailRoute`.
/// Notifications is still Chunk 13's — tapping the bell shows a "coming soon"
/// placeholder until that chunk lands. Also the entry point for incoming
/// Universal Links (`DeepLinkCoordinator`), matching Android where a deep link
/// resolves onto the shared back stack.
struct HomeFlowView: View {
    let dependencies: AppDependencies
    @ObservedObject private var deepLinks: DeepLinkCoordinator
    @StateObject private var viewModel: HomeViewModel
    @State private var path = NavigationPath()
    @State private var placeholderMessage: String?

    init(dependencies: AppDependencies) {
        self.dependencies = dependencies
        _deepLinks = ObservedObject(wrappedValue: dependencies.deepLinkCoordinator)
        _viewModel = StateObject(wrappedValue: HomeViewModel(dependencies: dependencies))
    }

    var body: some View {
        NavigationStack(path: $path) {
            HomeScreen(
                viewModel: viewModel,
                onOpenEvent: openEvent, onOpenSpecial: openSpecial, onOpenBusiness: openBusiness,
                onOpenNotifications: openNotifications,
                onExplore: { placeholderMessage = "Switch to the Explore tab to browse another city." },
                onSeeAll: { section in path.append(HomeRoute.seeAll(section)) }
            )
            .navigationDestination(for: HomeRoute.self) { route in
                switch route {
                case .seeAll(let section):
                    HomeSeeAllScreen(
                        section: section, viewModel: viewModel,
                        onOpenEvent: openEvent, onOpenSpecial: openSpecial, onOpenBusiness: openBusiness
                    )
                }
            }
            .detailDestinations(dependencies: dependencies, path: $path)
        }
        .onReceive(deepLinks.$pendingRoute.compactMap { $0 }) { route in
            path.append(route)
            deepLinks.consume()
        }
        .alert("Coming soon", isPresented: Binding(get: { placeholderMessage != nil }, set: { if !$0 { placeholderMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(placeholderMessage ?? "")
        }
    }

    private func openEvent(_ id: String) {
        path.append(DetailRoute.event(id: id))
    }

    private func openSpecial(_ id: String) {
        path.append(DetailRoute.special(id: id))
    }

    private func openBusiness(_ id: String) {
        path.append(DetailRoute.business(id: id))
    }

    private func openNotifications() {
        placeholderMessage = "Your notification feed is coming in a future update."
    }
}
