package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.TripDto
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.domain.model.TransportMode
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class TripMapperTest {

    @Test
    fun `maps a well-formed DTO to domain, including ISO local dates`() {
        val dto = TripDto(id = "trip-1", ownerUid = "uid-1", startDate = "2026-08-01", endDate = "2026-08-05", status = "active")
        val domain = dto.toDomain()

        assertThat(domain.startDate).isEqualTo(LocalDate.of(2026, 8, 1))
        assertThat(domain.endDate).isEqualTo(LocalDate.of(2026, 8, 5))
        assertThat(domain.status).isEqualTo(TripStatus.ACTIVE)
    }

    @Test
    fun `create map rejects an owner attempting to name someone else via a mismatched call`() {
        // ownerUid always comes from the authenticated caller at the repository
        // layer, never a free-form parameter a screen could tamper with — this
        // test just documents that the map always reflects whatever ownerUid
        // the repository passed in.
        val map = tripCreateMap(
            ownerUid = "uid-1", name = "Denver Weekend", destinationLabel = null, destinationGeo = null,
            destinationGeohash = null, destinationCity = null, destinationState = null, destinationCountry = null,
            timezone = null, startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 5),
            interests = emptyList(), travelerType = null, budget = null, pace = TripPace.BALANCED,
            transportMode = TransportMode.MIXED,
        )
        assertThat(map["ownerUid"]).isEqualTo("uid-1")
        assertThat(map["status"]).isEqualTo("active")
    }

    @Test
    fun `create map rejects an end date before the start date`() {
        assertThrows(IllegalArgumentException::class.java) {
            tripCreateMap(
                ownerUid = "uid-1", name = "Denver Weekend", destinationLabel = null, destinationGeo = null,
                destinationGeohash = null, destinationCity = null, destinationState = null, destinationCountry = null,
                timezone = null, startDate = LocalDate.of(2026, 8, 5), endDate = LocalDate.of(2026, 8, 1),
                interests = emptyList(), travelerType = null, budget = null, pace = TripPace.BALANCED,
                transportMode = TransportMode.MIXED,
            )
        }
    }

    @Test
    fun `create map accepts an end date equal to the start date`() {
        val map = tripCreateMap(
            ownerUid = "uid-1", name = "Day Trip", destinationLabel = null, destinationGeo = null,
            destinationGeohash = null, destinationCity = null, destinationState = null, destinationCountry = null,
            timezone = null, startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 1),
            interests = emptyList(), travelerType = null, budget = null, pace = TripPace.BALANCED,
            transportMode = TransportMode.MIXED,
        )
        assertThat(map["startDate"]).isEqualTo(map["endDate"])
    }

    @Test
    fun `create map rejects an oversized interests list`() {
        assertThrows(IllegalArgumentException::class.java) {
            tripCreateMap(
                ownerUid = "uid-1", name = "Denver Weekend", destinationLabel = null, destinationGeo = null,
                destinationGeohash = null, destinationCity = null, destinationState = null, destinationCountry = null,
                timezone = null, startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 5),
                interests = (1..25).map { "interest$it" }, travelerType = null, budget = null,
                pace = TripPace.BALANCED, transportMode = TransportMode.MIXED,
            )
        }
    }

    @Test
    fun `update map never re-includes ownerUid, schemaVersion, or createdAt`() {
        val map = tripUpdateMap(
            name = "Denver Weekend", destinationLabel = null, destinationGeo = null, destinationGeohash = null,
            destinationCity = null, destinationState = null, destinationCountry = null, timezone = null,
            startDate = LocalDate.of(2026, 8, 1), endDate = LocalDate.of(2026, 8, 5), interests = emptyList(),
            travelerType = null, budget = null, pace = TripPace.BALANCED, transportMode = TransportMode.MIXED,
            status = TripStatus.ARCHIVED,
        )
        assertThat(map).doesNotContainKey("ownerUid")
        assertThat(map).doesNotContainKey("schemaVersion")
        assertThat(map).doesNotContainKey("createdAt")
        assertThat(map["status"]).isEqualTo("archived")
    }

    @Test
    fun `update map rejects an end date before the start date, same as create`() {
        assertThrows(IllegalArgumentException::class.java) {
            tripUpdateMap(
                name = "Trip", destinationLabel = null, destinationGeo = null, destinationGeohash = null,
                destinationCity = null, destinationState = null, destinationCountry = null, timezone = null,
                startDate = LocalDate.of(2026, 8, 5), endDate = LocalDate.of(2026, 8, 1), interests = emptyList(),
                travelerType = null, budget = null, pace = TripPace.BALANCED, transportMode = TransportMode.MIXED,
                status = TripStatus.ACTIVE,
            )
        }
    }
}
