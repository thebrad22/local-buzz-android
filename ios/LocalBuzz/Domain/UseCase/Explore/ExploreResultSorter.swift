import Foundation

/// One comparator per `ExploreSortOption` over the combined, already-filtered
/// result list. A field a given item type doesn't have always sorts that
/// item after every item that does have the field. Mirrors Android's
/// `domain.usecase.explore.ExploreResultSorter`.
enum ExploreResultSorter {
    static func sort(items: [FeedItem], sort: ExploreSortOption, normalizedQuery: String, now: Date, radiusMiles: Double) -> [FeedItem] {
        switch sort {
        case .recommended:
            return items.sorted { ExploreRelevanceScorer.score(item: $0, radiusMiles: radiusMiles, normalizedQuery: normalizedQuery, now: now)
                > ExploreRelevanceScorer.score(item: $1, radiusMiles: radiusMiles, normalizedQuery: normalizedQuery, now: now) }
        case .nearest:
            return items.sorted { $0.distanceMiles < $1.distanceMiles }
        case .soonest:
            return items.sorted { soonestSortKey($0) < soonestSortKey($1) }
        case .mostPopular:
            return items.sorted { popularity($0) > popularity($1) }
        case .newest:
            return items.sorted { newestSortKey($0) > newestSortKey($1) }
        case .priceLowToHigh:
            return items.sorted { priceSortKey($0) < priceSortKey($1) }
        }
    }

    private static func soonestInstant(_ item: FeedItem) -> Date? {
        switch item {
        case .event(let e): return e.event.startAt
        case .special(let s): return s.special.expiresAt
        case .business: return nil
        }
    }

    private static func soonestSortKey(_ item: FeedItem) -> Date { soonestInstant(item) ?? .distantFuture }

    private static func popularity(_ item: FeedItem) -> Double {
        switch item {
        case .event(let e): return e.event.popularityScore
        case .special(let s): return s.special.popularityScore
        case .business: return 0.0
        }
    }

    private static func createdAt(_ item: FeedItem) -> Date? {
        switch item {
        case .event(let e): return e.event.createdAt
        case .special(let s): return s.special.createdAt
        case .business(let b): return b.business.createdAt
        }
    }

    private static func newestSortKey(_ item: FeedItem) -> Date { createdAt(item) ?? .distantPast }

    private static func price(_ item: FeedItem) -> Double? {
        switch item {
        case .event(let e): return e.event.cost?.minAmount
        case .special(let s): return s.special.offerPrice ?? s.special.originalPrice
        case .business: return nil
        }
    }

    private static func priceSortKey(_ item: FeedItem) -> Double { price(item) ?? .greatestFiniteMagnitude }
}
