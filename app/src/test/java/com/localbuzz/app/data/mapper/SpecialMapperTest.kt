package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.Timestamp
import com.localbuzz.app.data.dto.SpecialDto
import com.localbuzz.app.domain.model.SpecialStatus
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class SpecialMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val now = Timestamp.now()
        val dto = SpecialDto(id = "spc-1", status = "published", startsAt = now, expiresAt = now)
        val domain = dto.toDomain()

        assertThat(domain.id).isEqualTo("spc-1")
        assertThat(domain.status).isEqualTo(SpecialStatus.PUBLISHED)
    }

    @Test
    fun `create map forces zero popularity and unsponsored regardless of caller intent`() {
        val start = Instant.now()
        val map = specialCreateMap(
            ownerUid = "uid-1", businessId = "biz-1", title = "Happy Hour", normalizedTitle = "happy hour",
            description = null, imageUrl = null, originalPrice = 10.0, offerPrice = 5.0, currency = "USD",
            couponCode = null, terms = null, startsAt = start, expiresAt = start.plus(1, ChronoUnit.DAYS),
            redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false,
            quantityCap = null, address = null, geo = null, geohash = null, city = null, state = null,
            country = null, timezone = null,
        )

        assertThat(map["sponsored"]).isEqualTo(false)
        assertThat(map["popularityScore"]).isEqualTo(0.0)
        assertThat(map["status"]).isEqualTo("draft")
    }

    @Test
    fun `create map rejects expiration before start`() {
        val start = Instant.now()
        assertThrows(IllegalArgumentException::class.java) {
            specialCreateMap(
                ownerUid = "uid-1", businessId = "biz-1", title = "Happy Hour", normalizedTitle = "happy hour",
                description = null, imageUrl = null, originalPrice = null, offerPrice = null, currency = null,
                couponCode = null, terms = null, startsAt = start, expiresAt = start.minusSeconds(60),
                redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false,
                quantityCap = null, address = null, geo = null, geohash = null, city = null, state = null,
                country = null, timezone = null,
            )
        }
    }

    @Test
    fun `create map rejects a negative price`() {
        val start = Instant.now()
        assertThrows(IllegalArgumentException::class.java) {
            specialCreateMap(
                ownerUid = "uid-1", businessId = "biz-1", title = "Happy Hour", normalizedTitle = "happy hour",
                description = null, imageUrl = null, originalPrice = -5.0, offerPrice = null, currency = null,
                couponCode = null, terms = null, startsAt = start, expiresAt = start.plus(1, ChronoUnit.DAYS),
                redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false,
                quantityCap = null, address = null, geo = null, geohash = null, city = null, state = null,
                country = null, timezone = null,
            )
        }
    }

    @Test
    fun `create map rejects an oversized coupon code`() {
        val start = Instant.now()
        assertThrows(IllegalArgumentException::class.java) {
            specialCreateMap(
                ownerUid = "uid-1", businessId = "biz-1", title = "Happy Hour", normalizedTitle = "happy hour",
                description = null, imageUrl = null, originalPrice = null, offerPrice = null, currency = null,
                couponCode = "x".repeat(41), terms = null, startsAt = start, expiresAt = start.plus(1, ChronoUnit.DAYS),
                redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false,
                quantityCap = null, address = null, geo = null, geohash = null, city = null, state = null,
                country = null, timezone = null,
            )
        }
    }
}
