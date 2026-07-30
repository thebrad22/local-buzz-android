import Foundation

/// A single card in a feed section (Home's rails, Explore's results/trending)
/// — wraps whichever domain entity it represents plus the two things every
/// section/card needs that aren't part of the entity itself: distance from
/// the active discovery location, and whether it's a sponsored placement.
/// `Business` has no `sponsored` field server-side, so `.business` is never
/// sponsored. Mirrors Android's `feature.home.model.FeedItem` sealed
/// interface. Ported here (not in a dedicated Chunk 5 session, which hasn't
/// run yet) because Chunk 6 (Explore) has a hard dependency on it — a
/// necessary boundary extension, same category as Chunk 3a/4's narrow,
/// documented extensions outside their literal file-ownership list. A future
/// Chunk 5 session should treat this file (and the rest of `Feature/Home/`
/// ported here) as already shipped, not re-port it.
enum FeedItem: Identifiable {
    case event(EventItem)
    case special(SpecialItem)
    case business(BusinessItem)

    struct EventItem {
        let event: Event
        let distanceMiles: Double
        let sponsored: Bool
    }

    struct SpecialItem {
        let special: Special
        let distanceMiles: Double
        let sponsored: Bool
        /// Best-effort join against the same refresh's nearby-businesses
        /// batch — `Special` has no embedded business name. Explore never
        /// populates this (`EXPLORE.md`'s known limitations); Home would.
        var businessName: String?
        var isBusinessVerified: Bool = false
    }

    struct BusinessItem {
        let business: Business
        let distanceMiles: Double
    }

    var distanceMiles: Double {
        switch self {
        case .event(let item): return item.distanceMiles
        case .special(let item): return item.distanceMiles
        case .business(let item): return item.distanceMiles
        }
    }

    var sponsored: Bool {
        switch self {
        case .event(let item): return item.sponsored
        case .special(let item): return item.sponsored
        case .business: return false
        }
    }

    /// A stable identity for list keys / dedup, independent of section.
    var id: String {
        switch self {
        case .event(let item): return "event_\(item.event.id)"
        case .special(let item): return "special_\(item.special.id)"
        case .business(let item): return "business_\(item.business.id)"
        }
    }
}
