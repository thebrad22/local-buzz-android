import SwiftUI

/// Home's own sub-destinations — `NavigationPath`-pushed, all sharing the one
/// `HomeViewModel` instance `HomeFlowView` owns, the same per-tab
/// `NavigationStack` + `NavigationPath` coordinator pattern Chunk 4's
/// `AuthFlowView`/`OnboardingFlowView` and Chunk 6's `ExploreFlowView`
/// established. Mirrors Android's `feature.home.homeScreen(navController)`.
enum HomeRoute: Hashable {
    case seeAll(HomeSection)
}

/// Cross-tab detail destinations (Event/Special/Business detail) are Chunk 7's
/// territory and not yet ported, and Notifications is Chunk 13's — tapping a
/// card or the bell currently shows a "coming soon" placeholder instead of
/// navigating, same stub pattern `ExploreFlowView` already established for
/// its own forward dependencies. Replace these closures with real navigation
/// once those chunks land.
struct HomeFlowView: View {
    @StateObject private var viewModel: HomeViewModel
    @State private var path = NavigationPath()
    @State private var placeholderMessage: String?

    init(dependencies: AppDependencies) {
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
        }
        .alert("Coming soon", isPresented: Binding(get: { placeholderMessage != nil }, set: { if !$0 { placeholderMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(placeholderMessage ?? "")
        }
    }

    private func openEvent(_ id: String) {
        placeholderMessage = "Event details are coming in a later update."
    }

    private func openSpecial(_ id: String) {
        placeholderMessage = "Special details are coming in a later update."
    }

    private func openBusiness(_ id: String) {
        placeholderMessage = "Business details are coming in a later update."
    }

    private func openNotifications() {
        placeholderMessage = "Your notification feed is coming in a future update."
    }
}
