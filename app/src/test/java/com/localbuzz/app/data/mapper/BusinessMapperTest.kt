package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.firestore.GeoPoint
import com.localbuzz.app.data.dto.BusinessDto
import com.localbuzz.app.data.dto.DayHoursDto
import com.localbuzz.app.data.dto.BusinessHoursDto
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.SocialLinks
import org.junit.Assert.assertThrows
import org.junit.Test

class BusinessMapperTest {

    @Test
    fun `maps a well-formed DTO to domain, including nested hours and geo`() {
        val dto = BusinessDto(
            id = "biz-1",
            ownerUid = "uid-1",
            name = "Corner Cafe",
            geo = GeoPoint(39.7392, -104.9903),
            geohash = "9xj6",
            verificationStatus = "verified",
            status = "active",
            hours = BusinessHoursDto(
                timezone = "America/Denver",
                weekly = mapOf("monday" to DayHoursDto(closed = false)),
            ),
        )

        val domain = dto.toDomain()

        assertThat(domain.id).isEqualTo("biz-1")
        assertThat(domain.verificationStatus).isEqualTo(BusinessVerificationStatus.VERIFIED)
        assertThat(domain.status).isEqualTo(BusinessStatus.ACTIVE)
        assertThat(domain.hours?.weekly?.get("monday")?.closed).isFalse()
        assertThat(domain.geo?.longitude).isEqualTo(-104.9903)
    }

    @Test
    fun `create map forces unverified status and empty managers regardless of caller intent`() {
        val map = businessCreateMap(
            ownerUid = "uid-1",
            name = "Corner Cafe",
            normalizedName = "corner cafe",
            slug = "corner-cafe",
            category = "food",
            description = null,
            email = null,
            phone = null,
            websiteUrl = null,
            socialLinks = SocialLinks(),
            address = null,
            geo = null,
            geohash = null,
            city = null,
            state = null,
            country = null,
            timezone = null,
        )

        assertThat(map["verificationStatus"]).isEqualTo("unverified")
        assertThat(map["managerUids"]).isEqualTo(emptyList<String>())
        assertThat(map["status"]).isEqualTo("draft")
    }

    @Test
    fun `create map rejects an empty name`() {
        assertThrows(IllegalArgumentException::class.java) {
            businessCreateMap(
                ownerUid = "uid-1",
                name = "",
                normalizedName = "",
                slug = "x",
                category = "food",
                description = null,
                email = null,
                phone = null,
                websiteUrl = null,
                socialLinks = SocialLinks(),
                address = null,
                geo = null,
                geohash = null,
                city = null,
                state = null,
                country = null,
                timezone = null,
            )
        }
    }

    @Test
    fun `profile update map never includes verificationStatus or managerUids`() {
        val map = businessProfileUpdateMap(
            name = "New Name",
            description = null,
            email = null,
            phone = null,
            websiteUrl = null,
            socialLinks = null,
            address = null,
            logoUrl = null,
            coverImageUrl = null,
        )

        assertThat(map).doesNotContainKey("verificationStatus")
        assertThat(map).doesNotContainKey("managerUids")
        assertThat(map).doesNotContainKey("status")
    }
}
