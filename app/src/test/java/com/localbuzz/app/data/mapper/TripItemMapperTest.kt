package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.TripItemDto
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.TripItemType
import org.junit.Assert.assertThrows
import org.junit.Test

class TripItemMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = TripItemDto(id = "item-1", type = "custom", title = "Dinner", date = "2026-08-02")
        val domain = dto.toDomain(tripId = "trip-1")

        assertThat(domain.tripId).isEqualTo("trip-1")
        assertThat(domain.type).isEqualTo(TripItemType.CUSTOM)
        assertThat(domain.date.toString()).isEqualTo("2026-08-02")
    }

    @Test
    fun `create map forces verificationStatus to unverified even for an external event`() {
        val map = tripItemCreateMap(
            type = TripItemType.EXTERNAL_EVENT, eventId = null, externalEventSnapshot = null,
            title = "Rooftop Concert", date = null, startTime = null, endTime = null, timezone = null,
            venueName = null, address = null, geo = null, costLabel = null,
            sourceType = SourceType.EXTERNAL, sourceUrl = "https://example.com", sourceName = "Example",
            notes = null, sortOrder = 0, isFixed = false,
        )
        assertThat(map["verificationStatus"]).isEqualTo(EventVerificationStatus.UNVERIFIED.value)
    }

    @Test
    fun `create map rejects a non-http source URL scheme`() {
        assertThrows(IllegalArgumentException::class.java) {
            tripItemCreateMap(
                type = TripItemType.CUSTOM, eventId = null, externalEventSnapshot = null,
                title = "Dinner", date = null, startTime = null, endTime = null, timezone = null,
                venueName = null, address = null, geo = null, costLabel = null,
                sourceType = SourceType.USER_SUBMITTED, sourceUrl = "javascript:alert(1)", sourceName = null,
                notes = null, sortOrder = 0, isFixed = false,
            )
        }
    }

    @Test
    fun `create map rejects a sortOrder outside the allowed range`() {
        assertThrows(IllegalArgumentException::class.java) {
            tripItemCreateMap(
                type = TripItemType.CUSTOM, eventId = null, externalEventSnapshot = null,
                title = "Dinner", date = null, startTime = null, endTime = null, timezone = null,
                venueName = null, address = null, geo = null, costLabel = null,
                sourceType = SourceType.USER_SUBMITTED, sourceUrl = null, sourceName = null,
                notes = null, sortOrder = -1, isFixed = false,
            )
        }
    }

    @Test
    fun `create map rejects a blank title`() {
        assertThrows(IllegalArgumentException::class.java) {
            tripItemCreateMap(
                type = TripItemType.CUSTOM, eventId = null, externalEventSnapshot = null,
                title = "   ", date = null, startTime = null, endTime = null, timezone = null,
                venueName = null, address = null, geo = null, costLabel = null,
                sourceType = SourceType.USER_SUBMITTED, sourceUrl = null, sourceName = null,
                notes = null, sortOrder = 0, isFixed = false,
            )
        }
    }
}
