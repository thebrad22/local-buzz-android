package com.localbuzz.app.feature.explore

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.ExploreTestFixtures
import com.localbuzz.app.feature.home.model.FeedItem
import org.junit.Test

class ExploreCardSupportTest {

    @Test
    fun `map markers are built from the same feed items list mode renders`() {
        val event = FeedItem.EventItem(ExploreTestFixtures.event(id = "e1", geo = GeoLocation(1.0, 2.0)), 1.0, sponsored = false)
        val special = FeedItem.SpecialItem(ExploreTestFixtures.special(id = "s1", geo = GeoLocation(3.0, 4.0)), 2.0, sponsored = false)
        val business = FeedItem.BusinessItem(ExploreTestFixtures.business(id = "b1", geo = GeoLocation(5.0, 6.0)), 3.0)

        val markers = listOf(event, special, business).toMapMarkers()

        assertThat(markers).hasSize(3)
        assertThat(markers.map { it.type }).containsExactly(ExploreResultType.EVENTS, ExploreResultType.SPECIALS, ExploreResultType.BUSINESSES)
        assertThat(markers[0].position).isEqualTo(GeoLocation(1.0, 2.0))
    }

    @Test
    fun `items with no coordinates are excluded from the map rather than plotted at 0,0`() {
        val noCoords = FeedItem.EventItem(ExploreTestFixtures.event(geo = null), 1.0, sponsored = false)
        val withCoords = FeedItem.BusinessItem(ExploreTestFixtures.business(geo = GeoLocation(1.0, 1.0)), 1.0)

        val markers = listOf(noCoords, withCoords).toMapMarkers()

        assertThat(markers).hasSize(1)
        assertThat(markers.single().type).isEqualTo(ExploreResultType.BUSINESSES)
    }

    @Test
    fun `marker count is bounded`() {
        val items = List(10) { FeedItem.BusinessItem(ExploreTestFixtures.business(id = "b$it", geo = GeoLocation(it.toDouble(), 0.0)), it.toDouble()) }
        val markers = items.toMapMarkers(maxMarkers = 3)
        assertThat(markers).hasSize(3)
    }

    @Test
    fun `isSaved reflects the saved-item id derived from entity type and id`() {
        val event = FeedItem.EventItem(ExploreTestFixtures.event(id = "e1"), 1.0, sponsored = false)
        val savedIds = setOf(com.localbuzz.app.data.datasource.firestore.FirestorePaths.savedItemId("event", "e1"))
        assertThat(event.isSaved(savedIds)).isTrue()
        assertThat(event.isSaved(emptySet())).isFalse()
    }
}
