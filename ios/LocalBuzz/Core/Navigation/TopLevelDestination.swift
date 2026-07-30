import Foundation

/// One entry per bottom-navigation tab, mirroring Android's
/// `TopLevelDestination` enum (`core/navigation/TopLevelDestination.kt`) —
/// same order, same tab set (APP_SPEC.md §3.1). Icons now come from Chunk 2's
/// ported `LocalBuzzIcons` (SF Symbol equivalents of Android's bundled
/// Material icon set) instead of Chunk 1's ad-hoc placeholders.
enum TopLevelDestination: CaseIterable, Identifiable, Equatable {
    case home
    case explore
    case buzz
    case trips
    case account

    var id: Self { self }

    var title: String {
        switch self {
        case .home: return "Home"
        case .explore: return "Explore"
        case .buzz: return "Buzz"
        case .trips: return "Trips"
        case .account: return "Account"
        }
    }

    var systemImage: String {
        switch self {
        case .home: return LocalBuzzIcons.homeOutlined
        case .explore: return LocalBuzzIcons.exploreOutlined
        case .buzz: return LocalBuzzIcons.buzzOutlined
        case .trips: return LocalBuzzIcons.tripsOutlined
        case .account: return LocalBuzzIcons.accountOutlined
        }
    }

    var selectedSystemImage: String {
        switch self {
        case .home: return LocalBuzzIcons.homeFilled
        case .explore: return LocalBuzzIcons.exploreFilled
        case .buzz: return LocalBuzzIcons.buzzFilled
        case .trips: return LocalBuzzIcons.tripsFilled
        case .account: return LocalBuzzIcons.accountFilled
        }
    }
}
