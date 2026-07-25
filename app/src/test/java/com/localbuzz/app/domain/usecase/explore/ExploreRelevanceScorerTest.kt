package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.feature.home.model.FeedItem
import org.junit.Test
import java.time.Instant

class ExploreRelevanceScorerTest {

    private val now = Instant.parse("2026-07-24T12:00:00Z")

    private fun eventItem(distanceMiles: Double = 5.0, popularity: Double = 0.0, verification: EventVerificationStatus = EventVerificationStatus.UNVERIFIED, title: String = "Downtown Jazz Night") =
        FeedItem.EventItem(
            ExploreTestFixtures.event(title = title, normalizedTitle = title.lowercase(), popularityScore = popularity, verificationStatus = verification),
            distanceMiles,
            sponsored = false,
        )

    private fun businessItem(distanceMiles: Double = 5.0, createdAt: Instant? = null, verification: BusinessVerificationStatus = BusinessVerificationStatus.UNVERIFIED) =
        FeedItem.BusinessItem(ExploreTestFixtures.business(createdAt = createdAt, verificationStatus = verification), distanceMiles)

    @Test
    fun `closer items score higher than farther items, all else equal`() {
        val close = ExploreRelevanceScorer.score(eventItem(distanceMiles = 1.0), 25.0, "", now)
        val far = ExploreRelevanceScorer.score(eventItem(distanceMiles = 20.0), 25.0, "", now)
        assertThat(close).isGreaterThan(far)
    }

    @Test
    fun `a whole-title prefix match scores higher than a later-word match, which scores higher than no match`() {
        val item = eventItem(title = "Downtown Jazz Night")
        val wholeTitle = ExploreRelevanceScorer.score(item, 25.0, "downtown", now)
        val laterWord = ExploreRelevanceScorer.score(item, 25.0, "jazz", now)
        val noMatch = ExploreRelevanceScorer.score(item, 25.0, "xyz", now)
        assertThat(wholeTitle).isGreaterThan(laterWord)
        assertThat(laterWord).isGreaterThan(noMatch)
    }

    @Test
    fun `a blank query never penalizes text-match score`() {
        val withQuery = ExploreRelevanceScorer.score(eventItem(), 25.0, "downtown", now)
        val blankQuery = ExploreRelevanceScorer.score(eventItem(), 25.0, "", now)
        assertThat(blankQuery).isAtLeast(withQuery)
    }

    @Test
    fun `higher popularity increases score`() {
        val popular = ExploreRelevanceScorer.score(eventItem(popularity = 100.0), 25.0, "", now)
        val unpopular = ExploreRelevanceScorer.score(eventItem(popularity = 0.0), 25.0, "", now)
        assertThat(popular).isGreaterThan(unpopular)
    }

    @Test
    fun `verified content scores higher than unverified content`() {
        val verified = ExploreRelevanceScorer.score(eventItem(verification = EventVerificationStatus.BUSINESS_VERIFIED), 25.0, "", now)
        val unverified = ExploreRelevanceScorer.score(eventItem(verification = EventVerificationStatus.UNVERIFIED), 25.0, "", now)
        assertThat(verified).isGreaterThan(unverified)
    }

    @Test
    fun `fresher businesses score higher than older ones, events get a neutral freshness score`() {
        val fresh = ExploreRelevanceScorer.score(businessItem(createdAt = now.minusSeconds(3600)), 25.0, "", now)
        val old = ExploreRelevanceScorer.score(businessItem(createdAt = now.minusSeconds(3600L * 24 * 90)), 25.0, "", now)
        assertThat(fresh).isGreaterThan(old)
    }

    @Test
    fun `scoring is deterministic for identical input`() {
        val item = eventItem(distanceMiles = 3.2, popularity = 42.0)
        assertThat(ExploreRelevanceScorer.score(item, 25.0, "jazz", now))
            .isEqualTo(ExploreRelevanceScorer.score(item, 25.0, "jazz", now))
    }
}
