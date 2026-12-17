import SwiftUI

/// Tab-bar shell mirroring Android's `MainScreen.kt`: 5 tabs, same order
/// (Home, Explore, Buzz, Trips, Account per `TopLevelDestination.kt`).
/// Each tab is a placeholder view for now — Chunks 5-14 replace these with
/// the real ported screens. Uses a `NavigationStack` per tab; Android shares
/// a single `NavHostController` across a flatter nav graph instead, so later
/// chunks porting cross-tab destinations (business management, subscription,
/// saved items) must decide per `IOS_BUILD_PLAN.md`'s parity rule whether a
/// per-tab stack still reproduces Android's back-stack behavior, or whether
/// this needs to become a single shared navigation path/coordinator.
struct MainTabView: View {
    @EnvironmentObject private var dependencies: AppDependencies
    @State private var selection: TopLevelDestination = .home
    /// Called after the Account tab's sign-out completes — the host
    /// (`RootView`) re-runs `AppStartResolver`.
    var onSignedOut: () -> Void = {}

    var body: some View {
        TabView(selection: $selection) {
            ForEach(TopLevelDestination.allCases) { destination in
                tabContent(for: destination)
                    .tabItem {
                        Label(
                            destination.title,
                            systemImage: selection == destination ? destination.selectedSystemImage : destination.systemImage
                        )
                    }
                    .tag(destination)
            }
        }
        .tint(LocalBuzzColors.primary)
        // A Universal Link resolves onto the Home tab's stack (HomeFlowView
        // consumes `pendingRoute`) — switch there first.
        .onReceive(dependencies.deepLinkCoordinator.$pendingRoute.compactMap { $0 }) { _ in
            selection = .home
        }
        // Notification taps: trip reminders land on the Trips tab; a tap that
        // arrived while signed out is routed now that Main is showing. Also
        // registers this install's FCM token and refreshes `lastSeenAt`.
        .onReceive(dependencies.notificationRouter.$pendingTripId.compactMap { $0 }) { _ in
            selection = .trips
        }
        .task {
            dependencies.notificationRouter.consumePending()
            await dependencies.pushTokenService.registerCurrentToken()
            await dependencies.pushTokenService.touchLastSeenIfStale()
        }
    }

    @ViewBuilder
    private func tabContent(for destination: TopLevelDestination) -> some View {
        switch destination {
        case .home:
            // Chunk 5 — real Home feature, replacing the placeholder. Owns
            // its own `NavigationStack` internally (`HomeFlowView`).
            HomeFlowView(dependencies: dependencies)
        case .explore:
            // Chunk 6 — real Explore feature, replacing the placeholder.
            // Owns its own `NavigationStack` internally (`ExploreFlowView`).
            ExploreFlowView(dependencies: dependencies)
        case .trips:
            // Chunk 9b — real Trips feature, replacing the placeholder. Owns
            // its own `NavigationStack` internally (`TripsFlowView`).
            TripsFlowView(dependencies: dependencies)
        case .account:
            // Chunk 14 — real Account feature (14a: home, edit profile,
            // interests, location, help/about/privacy). Owns its own
            // `NavigationStack` internally (`AccountFlowView`).
            AccountFlowView(
                dependencies: dependencies,
                onOpenTrips: { selection = .trips },
                onSignedOut: onSignedOut
            )
        case .buzz:
            NavigationStack {
                PlaceholderTabView(destination: destination)
            }
        }
    }
}

private struct PlaceholderTabView: View {
    let destination: TopLevelDestination

    var body: some View {
        Text(destination.title)
            .navigationTitle(destination.title)
    }
}

#Preview {
    MainTabView().environmentObject(AppDependencies())
}
