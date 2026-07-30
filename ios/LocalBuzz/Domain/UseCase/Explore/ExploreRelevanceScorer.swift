import Foundation

/// Deterministic "Recommended" relevance score for Explore's mixed
/// event/special/business result list — no randomness, never reads a
/// protected profile field. Mirrors Android's
/// `domain.usecase.explore.ExploreRelevanceScorer`:
///
/// ```
/// score = 0.30 * distanceScore + 0.25 * textMatchScore + 0.20 * popularityScore
///       + 0.15 * verificationScore + 0.10 * freshnessScore
/// ```
enum ExploreRelevanceScorer {
    private static let freshnessWindowDays: Double = 60
    private static let trulyVerifiedEventStatuses: Set<EventVerificationStatus> = [.businessVerified, .adminVerified]

    static func score(item: FeedItem, radiusMiles: Double, normalizedQuery: String, now: Date) -> Double {
        0.30 * distanceScore(item.distanceMiles, radiusMiles: radiusMiles)
            + 0.25 * textMatchScore(item, normalizedQuery: normalizedQuery)
            + 0.20 * popularityScore(item)
            + 0.15 * verificationScore(item)
            + 0.10 * freshnessScore(item, now: now)
    }

    private static func distanceScore(_ distanceMiles: Double, radiusMiles: Double) -> Double {
        guard radiusMiles > 0.0 else { return 1.0 }
        return min(1.0, max(0.0, 1.0 - (distanceMiles / radiusMiles)))
    }

    private static func textMatchScore(_ item: FeedItem, normalizedQuery: String) -> Double {
        if normalizedQuery.isEmpty { return 1.0 }
        let title = normalizedTitle(item)
        let words = title.split(separator: " ")
        if title.hasPrefix(normalizedQuery) { return 1.0 }
        if let first = words.first, first.hasPrefix(normalizedQuery) { return 0.6 }
        if words.contains(where: { $0.hasPrefix(normalizedQuery) }) { return 0.3 }
        return 0.0
    }

    private static func normalizedTitle(_ item: FeedItem) -> String {
        switch item {
        case .event(let e): return e.event.normalizedTitle
        case .special(let s): return s.special.normalizedTitle
        case .business(let b): return b.business.normalizedName
        }
    }

    private static func popularityScore(_ item: FeedItem) -> Double {
        switch item {
        case .event(let e): return min(1.0, max(0.0, e.event.popularityScore / 100.0))
        case .special(let s): return min(1.0, max(0.0, s.special.popularityScore / 100.0))
        case .business: return 0.5
        }
    }

    private static func verificationScore(_ item: FeedItem) -> Double {
        switch item {
        case .event(let e): return trulyVerifiedEventStatuses.contains(e.event.verificationStatus) ? 1.0 : 0.0
        case .special(let s): return s.isBusinessVerified ? 1.0 : 0.0
        case .business(let b): return b.business.verificationStatus == .verified ? 1.0 : 0.0
        }
    }

    private static func freshnessScore(_ item: FeedItem, now: Date) -> Double {
        guard case .business(let businessItem) = item, let createdAt = businessItem.business.createdAt else { return 0.5 }
        let ageDays = max(0, now.timeIntervalSince(createdAt) / 86400.0)
        return min(1.0, max(0.0, 1.0 - (ageDays / freshnessWindowDays)))
    }
}
