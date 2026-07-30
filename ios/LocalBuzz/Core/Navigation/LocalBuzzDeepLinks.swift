import Foundation

/// Centralized public-link builders and parser (`DEEP_LINKS.md`) — the only
/// place an `https://localbuzz.app/...` URL string is built or matched on
/// iOS, mirroring Android's `LocalBuzzDeepLinks`. The domain is not hosted
/// yet (same state as Android): these links resolve correctly if the app
/// itself is handed the URL (`onOpenURL`), but tapping one outside the app
/// needs the hosted `apple-app-site-association` file (see
/// `ios/README.md`'s Universal Links section).
enum LocalBuzzDeepLinks {
    static let host = "localbuzz.app"
    private static let baseUrl = "https://\(host)"

    static func eventUrl(_ eventId: String) -> String { "\(baseUrl)/events/\(eventId)" }
    static func specialUrl(_ specialId: String) -> String { "\(baseUrl)/specials/\(specialId)" }
    static func businessUrl(_ businessId: String) -> String { "\(baseUrl)/businesses/\(businessId)" }

    /// Resolves an incoming URL to a detail route, or nil for anything that
    /// isn't exactly `https://localbuzz.app/{events|specials|businesses}/{id}`.
    static func resolve(_ url: URL) -> DetailRoute? {
        guard url.scheme?.lowercased() == "https", url.host?.lowercased() == host else { return nil }
        let parts = url.pathComponents.filter { $0 != "/" }
        guard parts.count == 2, !parts[1].isEmpty else { return nil }
        switch parts[0] {
        case "events": return .event(id: parts[1])
        case "specials": return .special(id: parts[1])
        case "businesses": return .business(id: parts[1])
        default: return nil
        }
    }
}
