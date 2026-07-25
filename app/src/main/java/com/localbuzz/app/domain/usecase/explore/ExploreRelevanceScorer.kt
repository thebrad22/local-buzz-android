package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.feature.home.model.FeedItem
import java.time.Duration
import java.time.Instant

/**
 * Deterministic "Recommended" relevance score for Explore's mixed
 * event/special/business result list -- no randomness, never reads a
 * protected profile field. Deliberately a separate, Explore-owned formula
 * rather than a reuse of `feature.home.ranking.HomeFeedRanker` (that one is
 * tailored to Home's fixed section weights and has no concept of a typed
 * search query):
 *
 * ```
 * score = 0.30 * distanceScore        (1.0 at the search center, 0.0 at radiusMiles)
 *       + 0.25 * textMatchScore       (1.0 no query typed or a whole-title prefix
 *                                       match; 0.6 first-word prefix match;
 *                                       0.3 a later word; 0.0 no match at all)
 *       + 0.20 * popularityScore      (popularityScore/100 clamped; 0.5 neutral
 *                                       for Business, which has no such field)
 *       + 0.15 * verificationScore    (1.0 admin/business-verified, 0.0 otherwise)
 *       + 0.10 * freshnessScore       (businesses only: 1.0 brand new, linearly
 *                                       down to 0.0 at 60 days old; 0.5 neutral
 *                                       for events/specials)
 * ```
 */
object ExploreRelevanceScorer {
    private const val FRESHNESS_WINDOW_DAYS = 60L

    fun score(item: FeedItem, radiusMiles: Double, normalizedQuery: String, now: Instant): Double {
        return 0.30 * distanceScore(item.distanceMiles, radiusMiles) +
            0.25 * textMatchScore(item, normalizedQuery) +
            0.20 * popularityScore(item) +
            0.15 * verificationScore(item) +
            0.10 * freshnessScore(item, now)
    }

    private fun distanceScore(distanceMiles: Double, radiusMiles: Double): Double {
        if (radiusMiles <= 0.0) return 1.0
        return (1.0 - (distanceMiles / radiusMiles)).coerceIn(0.0, 1.0)
    }

    private fun textMatchScore(item: FeedItem, normalizedQuery: String): Double {
        if (normalizedQuery.isEmpty()) return 1.0
        val title = normalizedTitle(item)
        val words = title.split(" ")
        return when {
            title.startsWith(normalizedQuery) -> 1.0
            words.firstOrNull()?.startsWith(normalizedQuery) == true -> 0.6
            words.any { it.startsWith(normalizedQuery) } -> 0.3
            else -> 0.0
        }
    }

    private fun normalizedTitle(item: FeedItem): String = when (item) {
        is FeedItem.EventItem -> item.event.normalizedTitle
        is FeedItem.SpecialItem -> item.special.normalizedTitle
        is FeedItem.BusinessItem -> item.business.normalizedName
    }

    private fun popularityScore(item: FeedItem): Double = when (item) {
        is FeedItem.EventItem -> (item.event.popularityScore / 100.0).coerceIn(0.0, 1.0)
        is FeedItem.SpecialItem -> (item.special.popularityScore / 100.0).coerceIn(0.0, 1.0)
        is FeedItem.BusinessItem -> 0.5
    }

    private fun verificationScore(item: FeedItem): Double = when (item) {
        is FeedItem.EventItem -> if (item.event.verificationStatus in TRULY_VERIFIED_EVENT_STATUSES) 1.0 else 0.0
        is FeedItem.SpecialItem -> if (item.isBusinessVerified) 1.0 else 0.0
        is FeedItem.BusinessItem -> if (item.business.verificationStatus == BusinessVerificationStatus.VERIFIED) 1.0 else 0.0
    }

    private fun freshnessScore(item: FeedItem, now: Instant): Double {
        val createdAt = (item as? FeedItem.BusinessItem)?.business?.createdAt ?: return 0.5
        val ageDays = Duration.between(createdAt, now).toDays().coerceAtLeast(0)
        return (1.0 - (ageDays.toDouble() / FRESHNESS_WINDOW_DAYS)).coerceIn(0.0, 1.0)
    }

    private val TRULY_VERIFIED_EVENT_STATUSES = setOf(
        EventVerificationStatus.BUSINESS_VERIFIED,
        EventVerificationStatus.ADMIN_VERIFIED,
    )
}
