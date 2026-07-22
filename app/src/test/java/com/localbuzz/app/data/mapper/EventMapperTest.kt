package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.Timestamp
import com.localbuzz.app.data.dto.EventDto
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class EventMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = EventDto(id = "evt-1", title = "Food Truck Friday", category = "food", status = "published", startAt = Timestamp.now())
        val domain = dto.toDomain()

        assertThat(domain.id).isEqualTo("evt-1")
        assertThat(domain.category).isEqualTo(EventCategory.FOOD)
        assertThat(domain.status).isEqualTo(EventStatus.PUBLISHED)
    }

    @Test
    fun `throws a clear error when startAt is missing instead of fabricating a time`() {
        val dto = EventDto(id = "evt-1", startAt = null)
        assertThrows(IllegalArgumentException::class.java) { dto.toDomain() }
    }

    @Test
    fun `create map forces unverified status and zero popularity regardless of caller intent`() {
        val map = eventCreateMap(
            ownerUid = "uid-1", businessId = "biz-1", organizerName = null,
            title = "Food Truck Friday", normalizedTitle = "food truck friday", description = null,
            category = EventCategory.FOOD, imageUrl = null, venueName = null, address = null,
            geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
            startAt = Instant.now(), endAt = null, cost = null, ticketUrl = null,
            familyFriendly = null, ageRestriction = null, capacity = null,
        )

        assertThat(map["verificationStatus"]).isEqualTo("unverified")
        assertThat(map["sponsored"]).isEqualTo(false)
        assertThat(map["popularityScore"]).isEqualTo(0.0)
        assertThat(map["sourceType"]).isEqualTo("business")
        assertThat(map["status"]).isEqualTo("draft")
    }

    @Test
    fun `create map rejects an end time before the start time`() {
        val start = Instant.now()
        assertThrows(IllegalArgumentException::class.java) {
            eventCreateMap(
                ownerUid = "uid-1", businessId = null, organizerName = null,
                title = "Food Truck Friday", normalizedTitle = "food truck friday", description = null,
                category = EventCategory.FOOD, imageUrl = null, venueName = null, address = null,
                geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
                startAt = start, endAt = start.minusSeconds(60), cost = null, ticketUrl = null,
                familyFriendly = null, ageRestriction = null, capacity = null,
            )
        }
    }

    @Test
    fun `create map rejects a non-http ticket URL scheme`() {
        assertThrows(IllegalArgumentException::class.java) {
            eventCreateMap(
                ownerUid = "uid-1", businessId = null, organizerName = null,
                title = "Food Truck Friday", normalizedTitle = "food truck friday", description = null,
                category = EventCategory.FOOD, imageUrl = null, venueName = null, address = null,
                geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
                startAt = Instant.now(), endAt = null, cost = null, ticketUrl = "javascript:alert(1)",
                familyFriendly = null, ageRestriction = null, capacity = null,
            )
        }
    }

    @Test
    fun `create map rejects a blank title`() {
        assertThrows(IllegalArgumentException::class.java) {
            eventCreateMap(
                ownerUid = "uid-1", businessId = null, organizerName = null,
                title = "   ", normalizedTitle = "", description = null,
                category = EventCategory.FOOD, imageUrl = null, venueName = null, address = null,
                geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
                startAt = Instant.now(), endAt = null, cost = null, ticketUrl = null,
                familyFriendly = null, ageRestriction = null, capacity = null,
            )
        }
    }

    @Test
    fun `publish map sets status to published and stamps publishedAt`() {
        val map = eventPublishMap()
        assertThat(map["status"]).isEqualTo("published")
        assertThat(map).containsKey("publishedAt")
    }
}
