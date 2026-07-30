import Foundation

/// The signals `HomeFeedRanker.score` needs for one candidate — deliberately
/// flat and Firebase/SwiftUI-agnostic so it's trivial to unit test. Built
/// from a `FeedItem` by the caller (`HomeViewModel`/its use case), never
/// computed inside a view. Mirrors Android's `feature.home.ranking.RankingInput`.
struct RankingInput {
    let distanceMiles: Double
    let radiusMiles: Double
    /// Nil for businesses — they have no event start time.
    let startAt: Date?
    let now: Date
    let matchesSelectedInterest: Bool
    let isVerified: Bool
    /// Raw server `popularityScore` — see `normalizePopularity` for the
    /// assumed scale.
    let popularityScore: Double
    /// Nil when freshness isn't meaningful for this item type (events —
    /// only "New Local Businesses" uses freshness today).
    var createdAt: Date? = nil
}

/// Deterministic, unit-testable Home ranking. Documented formula
/// (`HOME_FEED.md`):
///
/// ```
/// score = 0.30 * distanceScore
///       + 0.25 * timeRelevanceScore
///       + 0.20 * interestMatchScore
///       + 0.10 * verificationScore
///       + 0.10 * popularityScore
///       + 0.05 * freshnessScore
/// ```
///
/// Every component is in `[0.0, 1.0]`; weights sum to 1.0. No randomness, no
/// hidden boost for `FeedItem.sponsored` items — sponsored placement is a
/// separate, transparent step (`SponsoredPlacementPolicy`) applied *after*
/// organic and sponsored pools are each ranked by this same formula. Never
/// reads date of birth, gender, or any other protected/sensitive field
/// (`APP_SPEC.md` §8). Mirrors Android's `feature.home.ranking.HomeFeedRanker`.
enum HomeFeedRanker {
    private static let weightDistance = 0.30
    private static let weightTime = 0.25
    private static let weightInterest = 0.20
    private static let weightVerification = 0.10
    private static let weightPopularity = 0.10
    private static let weightFreshness = 0.05

    /// Assumed maximum of the server's `popularityScore` scale — see
    /// `HOME_FEED.md`'s known limitations (no server-enforced max exists
    /// yet); values above this are simply clamped to a perfect score.
    private static let assumedMaxPopularity = 100.0

    /// Events beyond this stop gaining extra "less relevant" penalty.
    private static let timeDecayWindowHours = 24.0 * 7

    /// Businesses older than this get no freshness credit at all — matches
    /// the "New Local Businesses" 60-day window (`APP_SPEC.md`).
    private static let freshnessWindowDays = 60.0

    static func score(_ input: RankingInput) -> Double {
        let distanceScore = min(max(1.0 - (input.distanceMiles / max(input.radiusMiles, 0.001)), 0.0), 1.0)
        let timeScore = timeRelevanceScore(input.startAt, input.now)
        let interestScore = input.matchesSelectedInterest ? 1.0 : 0.0
        let verificationScore = input.isVerified ? 1.0 : 0.0
        let popularityScore = normalizePopularity(input.popularityScore)
        let freshnessScore = freshnessScoreFor(input.createdAt, input.now)

        return weightDistance * distanceScore +
            weightTime * timeScore +
            weightInterest * interestScore +
            weightVerification * verificationScore +
            weightPopularity * popularityScore +
            weightFreshness * freshnessScore
    }

    /// 1.0 within the next 24h, decaying linearly to 0.5 across the
    /// following week, floored at 0.25 beyond that; already-started items
    /// (negative hoursUntil, e.g. an ongoing multi-day event) stay at the
    /// "happening very soon" ceiling rather than being penalized. Businesses
    /// (`startAt == nil`) get a neutral 0.5.
    private static func timeRelevanceScore(_ startAt: Date?, _ now: Date) -> Double {
        guard let startAt else { return 0.5 }
        let hoursUntil = startAt.timeIntervalSince(now) / 3600.0
        let value: Double
        switch hoursUntil {
        case ...24.0:
            value = 1.0
        case 24.0...timeDecayWindowHours:
            value = 1.0 - ((hoursUntil - 24.0) / (timeDecayWindowHours - 24.0)) * 0.5
        default:
            value = 0.25
        }
        return min(max(value, 0.0), 1.0)
    }

    private static func normalizePopularity(_ raw: Double) -> Double {
        min(max(raw / assumedMaxPopularity, 0.0), 1.0)
    }

    private static func freshnessScoreFor(_ createdAt: Date?, _ now: Date) -> Double {
        guard let createdAt else { return 0.5 }
        let days = now.timeIntervalSince(createdAt) / 86400.0
        return min(max(1.0 - (days / freshnessWindowDays), 0.0), 1.0)
    }
}
