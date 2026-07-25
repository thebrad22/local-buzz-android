package com.localbuzz.app.data.datasource.eventdiscovery

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryCostType
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryVerificationStatus
import org.junit.Test
import java.time.LocalDate

class EventDiscoveryFunctionsMapperTest {

    @Test
    fun `toCallablePayload includes every field the backend contract requires`() {
        val request = EventDiscoverySearchRequest(
            tripId = "trip-1",
            destinationLabel = "Denver, CO",
            destinationGeo = GeoLocation(39.7392, -104.9903),
            destinationTimezone = "America/Denver",
            startDate = LocalDate.of(2026, 8, 1),
            endDate = LocalDate.of(2026, 8, 5),
            categories = listOf(EventCategory.FOOD, EventCategory.LIVE_MUSIC),
            freeOnly = true,
            familyFriendly = false,
            radiusMiles = 25.0,
            cacheCursor = "10",
        )
        val payload = request.toCallablePayload()

        assertThat(payload["tripId"]).isEqualTo("trip-1")
        assertThat(payload["destinationLabel"]).isEqualTo("Denver, CO")
        assertThat(payload["destinationLatitude"]).isEqualTo(39.7392)
        assertThat(payload["destinationLongitude"]).isEqualTo(-104.9903)
        assertThat(payload["destinationTimezone"]).isEqualTo("America/Denver")
        assertThat(payload["startDate"]).isEqualTo("2026-08-01")
        assertThat(payload["endDate"]).isEqualTo("2026-08-05")
        assertThat(payload["categories"]).isEqualTo(listOf("food", "live_music"))
        assertThat(payload["freeOnly"]).isEqualTo(true)
        assertThat(payload["familyFriendly"]).isEqualTo(false)
        assertThat(payload["radiusMiles"]).isEqualTo(25.0)
        assertThat(payload["cacheCursor"]).isEqualTo("10")
    }

    @Test
    fun `toCallablePayload omits cacheCursor when null rather than sending an explicit null`() {
        val request = EventDiscoverySearchRequest(
            tripId = "trip-1",
            destinationLabel = "Denver, CO",
            destinationGeo = GeoLocation(39.7392, -104.9903),
            destinationTimezone = "America/Denver",
            startDate = LocalDate.of(2026, 8, 1),
            endDate = LocalDate.of(2026, 8, 5),
        )
        assertThat(request.toCallablePayload()).doesNotContainKey("cacheCursor")
    }

    @Test
    fun `parseDiscoverExternalEventsResponse parses a full well-formed response`() {
        val raw = mapOf(
            "status" to "ok",
            "candidates" to listOf(
                mapOf(
                    "candidateId" to "cand-1",
                    "title" to "Denver Summer Festival",
                    "description" to "A festival.",
                    "category" to "festival",
                    "organizerName" to "Denver Tourism",
                    "venueName" to "Civic Center Park",
                    "address" to "101 W 14th Ave",
                    "latitude" to 39.7391,
                    "longitude" to -104.9901,
                    "startAt" to "2026-08-02T18:00:00Z",
                    "endAt" to "2026-08-02T21:00:00Z",
                    "timezone" to "America/Denver",
                    "costType" to "free",
                    "minimumCost" to null,
                    "maximumCost" to null,
                    "currency" to null,
                    "displayCost" to "Free",
                    "ticketUrl" to null,
                    "sourceUrl" to "https://denver.gov/events",
                    "sourceName" to "City of Denver",
                    "sourceRetrievedAt" to "2026-07-24T00:00:00Z",
                    "confidence" to 0.9,
                    "verificationStatus" to "source_confirmed",
                    "familyFriendly" to true,
                    "ageRestriction" to null,
                ),
            ),
            "message" to null,
            "quota" to mapOf("used" to 1L, "limit" to 5L, "remaining" to 4L, "resetDate" to "2026-08-02"),
            "fromCache" to false,
            "nextCacheCursor" to null,
        )

        val result = parseDiscoverExternalEventsResponse(raw)

        assertThat(result.status).isEqualTo(EventDiscoveryResultStatus.OK)
        assertThat(result.candidates).hasSize(1)
        val candidate = result.candidates.first()
        assertThat(candidate.candidateId).isEqualTo("cand-1")
        assertThat(candidate.title).isEqualTo("Denver Summer Festival")
        assertThat(candidate.category).isEqualTo(EventCategory.FESTIVAL)
        assertThat(candidate.costType).isEqualTo(EventDiscoveryCostType.FREE)
        assertThat(candidate.verificationStatus).isEqualTo(EventDiscoveryVerificationStatus.SOURCE_CONFIRMED)
        assertThat(candidate.sourceUrl).isEqualTo("https://denver.gov/events")
        assertThat(result.quota.used).isEqualTo(1)
        assertThat(result.quota.limit).isEqualTo(5)
        assertThat(result.fromCache).isFalse()
    }

    @Test
    fun `parseDiscoverExternalEventsResponse drops a candidate missing a source URL rather than surfacing it half-formed`() {
        val raw = mapOf(
            "status" to "ok",
            "candidates" to listOf(
                mapOf(
                    "candidateId" to "cand-1",
                    "title" to "Bad Event",
                    "sourceUrl" to "",
                    "sourceName" to "Somewhere",
                    "startAt" to "2026-08-02T18:00:00Z",
                ),
            ),
            "quota" to mapOf("used" to 0L, "limit" to 5L, "remaining" to 5L, "resetDate" to "2026-08-02"),
            "fromCache" to false,
        )
        val result = parseDiscoverExternalEventsResponse(raw)
        assertThat(result.candidates).isEmpty()
    }

    @Test
    fun `parseDiscoverExternalEventsResponse drops a candidate with a javascript scheme source URL`() {
        val raw = mapOf(
            "status" to "ok",
            "candidates" to listOf(
                mapOf(
                    "candidateId" to "cand-1",
                    "title" to "Bad Event",
                    "sourceUrl" to "javascript:alert(1)",
                    "sourceName" to "Somewhere",
                    "startAt" to "2026-08-02T18:00:00Z",
                ),
            ),
            "quota" to mapOf("used" to 0L, "limit" to 5L, "remaining" to 5L, "resetDate" to "2026-08-02"),
            "fromCache" to false,
        )
        assertThat(parseDiscoverExternalEventsResponse(raw).candidates).isEmpty()
    }

    @Test
    fun `parseDiscoverExternalEventsResponse handles a completely empty or malformed raw payload without throwing`() {
        val result = parseDiscoverExternalEventsResponse(null)
        assertThat(result.status).isEqualTo(EventDiscoveryResultStatus.UNKNOWN)
        assertThat(result.candidates).isEmpty()
        assertThat(result.quota.used).isEqualTo(0)
    }

    @Test
    fun `parseDiscoverExternalEventsResponse maps every documented status string`() {
        listOf(
            "ok" to EventDiscoveryResultStatus.OK,
            "partial" to EventDiscoveryResultStatus.PARTIAL,
            "empty" to EventDiscoveryResultStatus.EMPTY,
            "service_not_configured" to EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED,
            "something_unexpected" to EventDiscoveryResultStatus.UNKNOWN,
        ).forEach { (raw, expected) ->
            val response = parseDiscoverExternalEventsResponse(
                mapOf("status" to raw, "candidates" to emptyList<Any>(), "quota" to emptyMap<String, Any>(), "fromCache" to false),
            )
            assertThat(response.status).isEqualTo(expected)
        }
    }
}
