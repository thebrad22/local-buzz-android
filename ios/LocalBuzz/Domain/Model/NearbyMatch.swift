import Foundation

/// Pairs a nearby-query result with its exact Haversine distance (miles) from
/// the query center — every geohash-bounded radius query (`BusinessRepository`,
/// `EventRepository`, `SpecialRepository`, ported in a later chunk) returns
/// this instead of a bare entity so callers (ranking, card display) never
/// recompute distance themselves. Mirrors Android's `NearbyMatch<T>`.
struct NearbyMatch<T> {
    let item: T
    let distanceMiles: Double
}

/// A page of nearby-query results plus whether any part of it was served
/// from Firestore's local cache rather than the live server — Home's
/// offline/stale-banner logic (`HOME_FEED.md`) reads `isFromCache` instead of
/// assuming every successful result means "live data." Mirrors Android's
/// `NearbyQueryPage<T>`.
struct NearbyQueryPage<T> {
    let matches: [NearbyMatch<T>]
    let isFromCache: Bool
}

/// Shared defaults for bounded nearby-radius queries — see `HOME_FEED.md`
/// for why there is no persistent cross-call cursor.
enum NearbyQueryDefaults {
    static let defaultLimit = 60
}
