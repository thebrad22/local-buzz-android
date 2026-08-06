package com.localbuzz.app.domain.usecase.business

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SocialLinks
import org.junit.Test

class ProfileCompletenessTest {

    private fun minimalBusiness(
        description: String? = null,
        email: String? = null,
        phone: String? = null,
        websiteUrl: String? = null,
        address: com.localbuzz.app.domain.model.Address? = null,
        hours: BusinessHours? = null,
        logoUrl: String? = null,
        coverImageUrl: String? = null,
        category: String = "food",
    ) = Business(
        id = "biz-1", schemaVersion = 1, ownerUid = "uid-1", managerUids = emptyList(), sourceType = com.localbuzz.app.domain.model.BusinessSourceType.USER_REGISTERED,
        name = "Joe's Diner", normalizedName = "joes diner", slug = "joes-diner", category = category,
        description = description, email = email, phone = phone, websiteUrl = websiteUrl,
        socialLinks = SocialLinks(), address = address, geo = null, geohash = null,
        city = null, state = null, country = null, timezone = null, hours = hours,
        logoUrl = logoUrl, coverImageUrl = coverImageUrl,
        verificationStatus = BusinessVerificationStatus.UNVERIFIED, verificationMethod = null,
        status = BusinessStatus.DRAFT, profileCompleteness = 0,
        createdAt = null, updatedAt = null, publishedAt = null,
    )

    @Test
    fun `name and category only scores 20`() {
        assertThat(ProfileCompleteness.calculate(minimalBusiness())).isEqualTo(20)
    }

    @Test
    fun `every optional field present scores 100`() {
        val business = minimalBusiness(
            description = "Great food.",
            email = "owner@example.com",
            address = com.localbuzz.app.domain.model.Address("123 Main St", null, "Denver", "CO", "80202", "US"),
            hours = BusinessHours(
                timezone = "America/Denver",
                weekly = mapOf("monday" to DayHours(closed = false, intervals = listOf(OpeningInterval("09:00", "17:00")))),
            ),
            logoUrl = "https://example.com/logo.jpg",
            coverImageUrl = "https://example.com/cover.jpg",
        )
        assertThat(ProfileCompleteness.calculate(business)).isEqualTo(100)
    }

    @Test
    fun `any one contact field satisfies the contact weight`() {
        val withPhoneOnly = minimalBusiness(phone = "555-123-4567")
        val withWebsiteOnly = minimalBusiness(websiteUrl = "https://example.com")
        assertThat(ProfileCompleteness.calculate(withPhoneOnly)).isEqualTo(ProfileCompleteness.calculate(withWebsiteOnly))
    }

    @Test
    fun `hours with every day closed does not count as complete`() {
        val allClosed = minimalBusiness(
            hours = BusinessHours(timezone = "America/Denver", weekly = mapOf("monday" to DayHours(closed = true))),
        )
        assertThat(ProfileCompleteness.calculate(allClosed)).isEqualTo(20)
    }
}
