import Foundation

/// The "RankHomeContent" use case (`APP_SPEC.md`): scores every candidate via
/// `HomeFeedRanker`, partitions organic vs. sponsored, ranks each pool
/// independently, then applies `SponsoredPlacementPolicy`. Kept as its own
/// type (not inlined into `HomeViewModel`) specifically so ranking stays
/// unit-testable without a view model/Firestore in the loop. Mirrors
/// Android's `feature.home.ranking.RankHomeContentUseCase`.
struct RankHomeContentUseCase {
    private static let verifiedEventStatuses: Set<EventVerificationStatus> = [
        .businessVerified, .adminVerified, .sourceBacked,
    ]

    func callAsFunction(
        items: [FeedItem],
        radiusMiles: Double,
        now: Date,
        selectedInterestIds: Set<String>,
        isProActive: Bool,
        limit: Int
    ) -> [FeedItem] {
        let sponsoredCandidates = items.filter { $0.sponsored }
        let organicCandidates = items.filter { !$0.sponsored }
        let organicRanked = organicCandidates.sorted { scoreFor($0, radiusMiles, now, selectedInterestIds) > scoreFor($1, radiusMiles, now, selectedInterestIds) }
        let sponsoredRanked = sponsoredCandidates.sorted { scoreFor($0, radiusMiles, now, selectedInterestIds) > scoreFor($1, radiusMiles, now, selectedInterestIds) }
        let placed = SponsoredPlacementPolicy.place(
            organicRanked: organicRanked,
            sponsoredRanked: sponsoredRanked,
            // Never shown for active Pro users — APP_SPEC.md "Sponsored content".
            isSponsoredEligible: !isProActive
        )
        return Array(placed.prefix(limit))
    }

    private func scoreFor(_ item: FeedItem, _ radiusMiles: Double, _ now: Date, _ selectedInterestIds: Set<String>) -> Double {
        let input: RankingInput
        switch item {
        case .event(let eventItem):
            let interestId = Self.interestId(forEventCategory: eventItem.event.category)
            input = RankingInput(
                distanceMiles: eventItem.distanceMiles,
                radiusMiles: radiusMiles,
                startAt: eventItem.event.startAt,
                now: now,
                matchesSelectedInterest: interestId.map { selectedInterestIds.contains($0) } ?? false,
                isVerified: Self.verifiedEventStatuses.contains(eventItem.event.verificationStatus),
                popularityScore: eventItem.event.popularityScore
            )
        case .special(let specialItem):
            // Reuses the same "time relevance" curve as an event's start
            // time — expiring soon is exactly as urgency-relevant as
            // starting soon, so the identical hours-until-X shape applies
            // (`HOME_FEED.md`). Special has no category field (see
            // `Special.swift`) — interest match never contributes positively
            // for specials, a documented limitation.
            input = RankingInput(
                distanceMiles: specialItem.distanceMiles,
                radiusMiles: radiusMiles,
                startAt: specialItem.special.expiresAt,
                now: now,
                matchesSelectedInterest: false,
                isVerified: false,
                popularityScore: specialItem.special.popularityScore
            )
        case .business(let businessItem):
            input = RankingInput(
                distanceMiles: businessItem.distanceMiles,
                radiusMiles: radiusMiles,
                startAt: nil,
                now: now,
                // Business.category is a free-form string (best-effort match).
                matchesSelectedInterest: selectedInterestIds.contains { $0.caseInsensitiveCompare(businessItem.business.category) == .orderedSame },
                isVerified: businessItem.business.verificationStatus == .verified,
                popularityScore: 0.0,
                createdAt: businessItem.business.createdAt
            )
        }
        return HomeFeedRanker.score(input)
    }

    /// Maps the event-content taxonomy onto the user-preference taxonomy —
    /// see `EventCategory.swift`/`InterestCategory.swift` doc comments for
    /// why they're deliberately separate enums. `nil` for categories with no
    /// interest-preference equivalent.
    private static func interestId(forEventCategory category: EventCategory) -> String? {
        switch category {
        case .food: return "food_drink"
        case .festival: return "festivals"
        case .liveMusic: return "live_music"
        case .nightlife: return "nightlife"
        case .sports: return "sports"
        case .family: return "family"
        case .outdoors: return "outdoors"
        case .artsCulture: return "arts_culture"
        case .shopping: return "shopping"
        case .community: return "community"
        case .wellness: return "wellness"
        case .travel: return "travel"
        case .other, .unknown: return nil
        }
    }
}
