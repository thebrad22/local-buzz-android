package com.localbuzz.app.feature.home.ranking

import java.time.Duration
import java.time.Instant

/**
 * The signals [HomeFeedRanker.score] needs for one candidate — deliberately
 * flat and Firebase/Compose-agnostic so it's trivial to unit test. Built
 * from a [com.localbuzz.app.feature.home.model.FeedItem] by the caller
 * (`HomeViewModel`/its use case), never computed inside a composable.
 */
data class RankingInput(
    val distanceMiles: Double,
    val radiusMiles: Double,
    /** Null for businesses — they have no event start time. */
    val startAt: Instant?,
    val now: Instant,
    val matchesSelectedInterest: Boolean,
    val isVerified: Boolean,
    /** Raw server `popularityScore` — see [normalizePopularity] for the
     * assumed scale. */
    val popularityScore: Double,
    /** Null when freshness isn't meaningful for this item type (events —
     * only "New Local Businesses" uses freshness today). */
    val createdAt: Instant? = null,
)

/**
 * Deterministic, unit-testable Home ranking. Documented formula
 * (`HOME_FEED.md`):
 *
 * ```
 * score = 0.30 * distanceScore
 *       + 0.25 * timeRelevanceScore
 *       + 0.20 * interestMatchScore
 *       + 0.10 * verificationScore
 *       + 0.10 * popularityScore
 *       + 0.05 * freshnessScore
 * ```
 *
 * Every component is in `[0.0, 1.0]`; weights sum to 1.0. No randomness, no
 * hidden boost for [com.localbuzz.app.feature.home.model.FeedItem.sponsored]
 * items — sponsored placement is a separate, transparent step
 * ([SponsoredPlacementPolicy]) applied *after* organic and sponsored pools
 * are each ranked by this same formula. Never reads date of birth, gender,
 * or any other protected/sensitive field (`APP_SPEC.md` §8).
 */
object HomeFeedRanker {
    private const val WEIGHT_DISTANCE = 0.30
    private const val WEIGHT_TIME = 0.25
    private const val WEIGHT_INTEREST = 0.20
    private const val WEIGHT_VERIFICATION = 0.10
    private const val WEIGHT_POPULARITY = 0.10
    private const val WEIGHT_FRESHNESS = 0.05

    /** Assumed maximum of the server's `popularityScore` scale — see
     * `HOME_FEED.md`'s known limitations (no server-enforced max exists
     * yet); values above this are simply clamped to a perfect score. */
    private const val ASSUMED_MAX_POPULARITY = 100.0

    /** Events beyond this stop gaining extra "less relevant" penalty. */
    private const val TIME_DECAY_WINDOW_HOURS = 24.0 * 7

    /** Businesses older than this get no freshness credit at all — matches
     * the "New Local Businesses" 60-day window (`APP_SPEC.md`). */
    private const val FRESHNESS_WINDOW_DAYS = 60.0

    fun score(input: RankingInput): Double {
        val distanceScore = (1.0 - (input.distanceMiles / input.radiusMiles.coerceAtLeast(0.001))).coerceIn(0.0, 1.0)
        val timeScore = timeRelevanceScore(input.startAt, input.now)
        val interestScore = if (input.matchesSelectedInterest) 1.0 else 0.0
        val verificationScore = if (input.isVerified) 1.0 else 0.0
        val popularityScore = normalizePopularity(input.popularityScore)
        val freshnessScore = freshnessScoreFor(input.createdAt, input.now)

        return WEIGHT_DISTANCE * distanceScore +
            WEIGHT_TIME * timeScore +
            WEIGHT_INTEREST * interestScore +
            WEIGHT_VERIFICATION * verificationScore +
            WEIGHT_POPULARITY * popularityScore +
            WEIGHT_FRESHNESS * freshnessScore
    }

    /** 1.0 within the next 24h, decaying linearly to 0.5 across the
     * following week, floored at 0.25 beyond that; already-started items
     * (negative hoursUntil, e.g. an ongoing multi-day event) stay at the
     * "happening very soon" ceiling rather than being penalized. Businesses
     * (`startAt == null`) get a neutral 0.5. */
    private fun timeRelevanceScore(startAt: Instant?, now: Instant): Double {
        if (startAt == null) return 0.5
        val hoursUntil = Duration.between(now, startAt).toMinutes() / 60.0
        return when {
            hoursUntil <= 24.0 -> 1.0
            hoursUntil <= TIME_DECAY_WINDOW_HOURS ->
                1.0 - ((hoursUntil - 24.0) / (TIME_DECAY_WINDOW_HOURS - 24.0)) * 0.5
            else -> 0.25
        }.coerceIn(0.0, 1.0)
    }

    private fun normalizePopularity(raw: Double): Double = (raw / ASSUMED_MAX_POPULARITY).coerceIn(0.0, 1.0)

    private fun freshnessScoreFor(createdAt: Instant?, now: Instant): Double {
        if (createdAt == null) return 0.5
        val days = Duration.between(createdAt, now).toDays().toDouble()
        return (1.0 - (days / FRESHNESS_WINDOW_DAYS)).coerceIn(0.0, 1.0)
    }
}
