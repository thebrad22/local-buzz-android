package com.localbuzz.app.feature.home.ranking

import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.feature.home.model.FeedItem
import java.time.Instant
import javax.inject.Inject

/**
 * The "RankHomeContent" use case (`APP_SPEC.md`): scores every candidate via
 * [HomeFeedRanker], partitions organic vs. sponsored, ranks each pool
 * independently, then applies [SponsoredPlacementPolicy]. Kept as its own
 * class (not inlined into `HomeViewModel`) specifically so ranking stays
 * unit-testable without a ViewModel/Firestore in the loop.
 */
class RankHomeContentUseCase @Inject constructor() {

    operator fun invoke(
        items: List<FeedItem>,
        radiusMiles: Double,
        now: Instant,
        selectedInterestIds: Set<String>,
        isProActive: Boolean,
        limit: Int,
    ): List<FeedItem> {
        val (sponsoredCandidates, organicCandidates) = items.partition { it.sponsored }
        val organicRanked = organicCandidates.sortedByDescending { scoreFor(it, radiusMiles, now, selectedInterestIds) }
        val sponsoredRanked = sponsoredCandidates.sortedByDescending { scoreFor(it, radiusMiles, now, selectedInterestIds) }
        val placed = SponsoredPlacementPolicy.place(
            organicRanked = organicRanked,
            sponsoredRanked = sponsoredRanked,
            // Never shown for active Pro users — APP_SPEC.md §"Sponsored content".
            isSponsoredEligible = !isProActive,
        )
        return placed.take(limit)
    }

    private fun scoreFor(item: FeedItem, radiusMiles: Double, now: Instant, selectedInterestIds: Set<String>): Double {
        val input = when (item) {
            is FeedItem.EventItem -> RankingInput(
                distanceMiles = item.distanceMiles,
                radiusMiles = radiusMiles,
                startAt = item.event.startAt,
                now = now,
                matchesSelectedInterest = interestIdForEventCategory(item.event.category)?.let { it in selectedInterestIds } ?: false,
                isVerified = item.event.verificationStatus in VERIFIED_EVENT_STATUSES,
                popularityScore = item.event.popularityScore,
            )
            is FeedItem.SpecialItem -> RankingInput(
                distanceMiles = item.distanceMiles,
                radiusMiles = radiusMiles,
                // Reuses the same "time relevance" curve as an event's
                // start time — expiring soon is exactly as urgency-relevant
                // as starting soon, so the identical hours-until-X shape
                // applies (`HOME_FEED.md`).
                startAt = item.special.expiresAt,
                now = now,
                // Special has no category field (see Special.kt) — interest
                // match never contributes positively for specials, a
                // documented limitation (`HOME_FEED.md`).
                matchesSelectedInterest = false,
                isVerified = false,
                popularityScore = item.special.popularityScore,
            )
            is FeedItem.BusinessItem -> RankingInput(
                distanceMiles = item.distanceMiles,
                radiusMiles = radiusMiles,
                startAt = null,
                now = now,
                // Business.category is a free-form string (best-effort match).
                matchesSelectedInterest = selectedInterestIds.any { it.equals(item.business.category, ignoreCase = true) },
                isVerified = item.business.verificationStatus == BusinessVerificationStatus.VERIFIED,
                popularityScore = 0.0,
                createdAt = item.business.createdAt,
            )
        }
        return HomeFeedRanker.score(input)
    }

    private companion object {
        val VERIFIED_EVENT_STATUSES = setOf(
            EventVerificationStatus.BUSINESS_VERIFIED,
            EventVerificationStatus.ADMIN_VERIFIED,
            EventVerificationStatus.SOURCE_BACKED,
        )

        /** Maps the event-content taxonomy onto the user-preference taxonomy
         * — see `EventCategory.kt`/`InterestCategory.kt` doc comments for why
         * they're deliberately separate enums. `null` for categories with no
         * interest-preference equivalent. */
        fun interestIdForEventCategory(category: EventCategory): String? = when (category) {
            EventCategory.FOOD -> "food_drink"
            EventCategory.FESTIVAL -> "festivals"
            EventCategory.LIVE_MUSIC -> "live_music"
            EventCategory.NIGHTLIFE -> "nightlife"
            EventCategory.SPORTS -> "sports"
            EventCategory.FAMILY -> "family"
            EventCategory.OUTDOORS -> "outdoors"
            EventCategory.ARTS_CULTURE -> "arts_culture"
            EventCategory.SHOPPING -> "shopping"
            EventCategory.COMMUNITY -> "community"
            EventCategory.WELLNESS -> "wellness"
            EventCategory.TRAVEL -> "travel"
            EventCategory.OTHER, EventCategory.UNKNOWN -> null
        }
    }
}
