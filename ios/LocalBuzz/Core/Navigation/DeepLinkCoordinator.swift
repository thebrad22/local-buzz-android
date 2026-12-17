import Foundation

/// Carries a resolved deep-link destination from `onOpenURL` (Universal
/// Links, `DEEP_LINKS.md`) to whichever stack consumes it. Android resolves a
/// deep link directly onto its single shared `NavHost`; iOS's per-tab stacks
/// need a hand-off point, and Home is the landing tab. A link that arrives
/// before the user is signed in/onboarded stays pending until `MainTabView`
/// appears and Home consumes it.
final class DeepLinkCoordinator: ObservableObject {
    @Published private(set) var pendingRoute: DetailRoute?

    func handle(_ url: URL) {
        if let route = LocalBuzzDeepLinks.resolve(url) { pendingRoute = route }
    }

    /// Programmatic open (notification taps) — same path as a Universal Link.
    func open(_ route: DetailRoute) { pendingRoute = route }

    func consume() { pendingRoute = nil }
}
