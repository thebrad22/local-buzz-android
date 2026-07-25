package com.localbuzz.app.feature.home.ranking

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class HomeFeedRankerTest {

    private val now = Instant.parse("2026-07-24T12:00:00Z")

    private fun baseInput(
        distanceMiles: Double = 5.0,
        radiusMiles: Double = 25.0,
        startAt: Instant? = now.plusSeconds(3600),
        matchesSelectedInterest: Boolean = false,
        isVerified: Boolean = false,
        popularityScore: Double = 0.0,
        createdAt: Instant? = null,
    ) = RankingInput(distanceMiles, radiusMiles, startAt, now, matchesSelectedInterest, isVerified, popularityScore, createdAt)

    @Test
    fun `closer items score higher than farther items, all else equal`() {
        val close = HomeFeedRanker.score(baseInput(distanceMiles = 1.0))
        val far = HomeFeedRanker.score(baseInput(distanceMiles = 20.0))
        assertThat(close).isGreaterThan(far)
    }

    @Test
    fun `items starting sooner score higher than items starting later`() {
        val soon = HomeFeedRanker.score(baseInput(startAt = now.plusSeconds(3600)))
        val later = HomeFeedRanker.score(baseInput(startAt = now.plusSeconds(3600 * 24 * 10)))
        assertThat(soon).isGreaterThan(later)
    }

    @Test
    fun `businesses with no start time get a neutral time-relevance score`() {
        val withoutStart = HomeFeedRanker.score(baseInput(startAt = null))
        val startingSoon = HomeFeedRanker.score(baseInput(startAt = now.plusSeconds(60)))
        val startingFar = HomeFeedRanker.score(baseInput(startAt = now.plusSeconds(3600 * 24 * 30)))
        assertThat(withoutStart).isLessThan(startingSoon)
        assertThat(withoutStart).isGreaterThan(startingFar)
    }

    @Test
    fun `interest match increases score`() {
        val matching = HomeFeedRanker.score(baseInput(matchesSelectedInterest = true))
        val notMatching = HomeFeedRanker.score(baseInput(matchesSelectedInterest = false))
        assertThat(matching).isGreaterThan(notMatching)
    }

    @Test
    fun `verified content scores higher than unverified content`() {
        val verified = HomeFeedRanker.score(baseInput(isVerified = true))
        val unverified = HomeFeedRanker.score(baseInput(isVerified = false))
        assertThat(verified).isGreaterThan(unverified)
    }

    @Test
    fun `higher popularity increases score`() {
        val popular = HomeFeedRanker.score(baseInput(popularityScore = 100.0))
        val unpopular = HomeFeedRanker.score(baseInput(popularityScore = 0.0))
        assertThat(popular).isGreaterThan(unpopular)
    }

    @Test
    fun `fresher content increases score, no freshness signal is neutral`() {
        val fresh = HomeFeedRanker.score(baseInput(createdAt = now.minusSeconds(3600)))
        val old = HomeFeedRanker.score(baseInput(createdAt = now.minusSeconds(3600L * 24 * 90)))
        val noSignal = HomeFeedRanker.score(baseInput(createdAt = null))
        assertThat(fresh).isGreaterThan(old)
        assertThat(noSignal).isGreaterThan(old)
    }

    @Test
    fun `scoring is deterministic for identical input`() {
        val input = baseInput(distanceMiles = 3.2, isVerified = true, popularityScore = 42.0)
        assertThat(HomeFeedRanker.score(input)).isEqualTo(HomeFeedRanker.score(input))
    }
}
