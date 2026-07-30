import Foundation

/// Transparent, deterministic sponsored-content placement — a separate step
/// from `HomeFeedRanker`, never a hidden boost baked into the ranking score
/// itself (`APP_SPEC.md`: "no hidden preference for sponsored items").
///
/// Policy (`HOME_FEED.md`): insert at most one sponsored item after every
/// `maxOrganicBeforeSponsored` organic items, walking `sponsoredRanked` in
/// order and never repeating an item within one placement call — if
/// `sponsoredRanked` runs out, no further sponsored slots are filled (never
/// loops back to the start). Sponsored organic-displacement never happens:
/// every organic item in `organicRanked` is kept, sponsored items are only
/// ever inserted between them. If there is no organic content at all (e.g. a
/// sparsely-covered area), eligible sponsored items are still shown on their
/// own — "must not displace all organic results" means sponsored can't crowd
/// out organic content that exists, not that it must be hidden when organic
/// content doesn't. Mirrors Android's `feature.home.ranking.SponsoredPlacementPolicy`.
enum SponsoredPlacementPolicy {
    /// "Maximum one sponsored card per six organic cards" (`APP_SPEC.md`).
    static let maxOrganicBeforeSponsored = 6

    static func place<T>(organicRanked: [T], sponsoredRanked: [T], isSponsoredEligible: Bool) -> [T] {
        guard isSponsoredEligible, !sponsoredRanked.isEmpty else { return organicRanked }
        guard !organicRanked.isEmpty else { return sponsoredRanked }
        var result: [T] = []
        result.reserveCapacity(organicRanked.count + sponsoredRanked.count)
        var sponsoredIndex = 0
        for (index, item) in organicRanked.enumerated() {
            result.append(item)
            let isBoundary = (index + 1) % maxOrganicBeforeSponsored == 0
            if isBoundary, sponsoredIndex < sponsoredRanked.count {
                result.append(sponsoredRanked[sponsoredIndex])
                sponsoredIndex += 1
            }
        }
        return result
    }
}
