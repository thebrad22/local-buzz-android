package com.localbuzz.app.domain.usecase.explore

import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import java.time.Instant

/** Minimal, defaulted domain-model factories for Explore's unit tests --
 * kept local to `domain.usecase.explore`'s own test package (this chunk's
 * file-ownership boundary) rather than shared with any other feature's
 * existing test fixtures. */
object ExploreTestFixtures {
    fun event(
        id: String = "event1",
        title: String = "Downtown Jazz Night",
        normalizedTitle: String = "downtown jazz night",
        category: EventCategory = EventCategory.LIVE_MUSIC,
        geo: GeoLocation? = GeoLocation(39.7392, -104.9903),
        timezone: String? = "America/Denver",
        startAt: Instant = Instant.parse("2026-07-25T20:00:00Z"),
        endAt: Instant? = null,
        cost: Cost? = null,
        familyFriendly: Boolean? = null,
        sourceType: SourceType = SourceType.BUSINESS,
        verificationStatus: EventVerificationStatus = EventVerificationStatus.UNVERIFIED,
        status: EventStatus = EventStatus.PUBLISHED,
        sponsored: Boolean = false,
        popularityScore: Double = 0.0,
        createdAt: Instant? = Instant.parse("2026-07-01T00:00:00Z"),
    ) = Event(
        id = id,
        schemaVersion = 1,
        ownerUid = "owner1",
        businessId = "biz1",
        organizerName = null,
        title = title,
        normalizedTitle = normalizedTitle,
        description = null,
        category = category,
        imageUrl = null,
        venueName = "The Venue",
        address = null,
        geo = geo,
        geohash = geo?.let { "9xj64fk3s" },
        city = "Denver",
        state = "CO",
        country = "US",
        timezone = timezone,
        startAt = startAt,
        endAt = endAt,
        recurrence = null,
        cost = cost,
        ticketUrl = null,
        familyFriendly = familyFriendly,
        ageRestriction = null,
        capacity = null,
        sourceType = sourceType,
        sourceUrl = null,
        sourceName = null,
        sourceRetrievedAt = null,
        sourceConfidence = null,
        verificationStatus = verificationStatus,
        status = status,
        sponsored = sponsored,
        popularityScore = popularityScore,
        createdAt = createdAt,
        updatedAt = null,
        publishedAt = null,
        cancelledAt = null,
    )

    fun special(
        id: String = "special1",
        title: String = "Happy Hour Special",
        normalizedTitle: String = "happy hour special",
        geo: GeoLocation? = GeoLocation(39.7392, -104.9903),
        timezone: String? = "America/Denver",
        startsAt: Instant = Instant.parse("2026-07-20T00:00:00Z"),
        expiresAt: Instant = Instant.parse("2026-08-20T00:00:00Z"),
        originalPrice: Double? = null,
        offerPrice: Double? = null,
        status: SpecialStatus = SpecialStatus.PUBLISHED,
        sponsored: Boolean = false,
        popularityScore: Double = 0.0,
        createdAt: Instant? = Instant.parse("2026-07-01T00:00:00Z"),
    ) = Special(
        id = id,
        schemaVersion = 1,
        ownerUid = "owner1",
        businessId = "biz1",
        title = title,
        normalizedTitle = normalizedTitle,
        description = null,
        imageUrl = null,
        originalPrice = originalPrice,
        offerPrice = offerPrice,
        currency = "USD",
        couponCode = null,
        terms = null,
        startsAt = startsAt,
        expiresAt = expiresAt,
        redemptionUrl = null,
        redemptionInstructions = null,
        inStore = true,
        online = false,
        quantityCap = null,
        address = null,
        geo = geo,
        geohash = geo?.let { "9xj64fk3s" },
        city = "Denver",
        state = "CO",
        country = "US",
        timezone = timezone,
        status = status,
        sponsored = sponsored,
        popularityScore = popularityScore,
        createdAt = createdAt,
        updatedAt = null,
        publishedAt = null,
    )

    fun business(
        id: String = "biz1",
        name: String = "Corner Cafe",
        normalizedName: String = "corner cafe",
        category: String = "food",
        geo: GeoLocation? = GeoLocation(39.7392, -104.9903),
        timezone: String? = "America/Denver",
        hours: BusinessHours? = null,
        verificationStatus: BusinessVerificationStatus = BusinessVerificationStatus.UNVERIFIED,
        status: BusinessStatus = BusinessStatus.ACTIVE,
        createdAt: Instant? = Instant.parse("2026-07-01T00:00:00Z"),
    ) = Business(
        id = id,
        schemaVersion = 1,
        ownerUid = "owner1",
        managerUids = emptyList(), sourceType = com.localbuzz.app.domain.model.BusinessSourceType.USER_REGISTERED,
        name = name,
        normalizedName = normalizedName,
        slug = "corner-cafe",
        category = category,
        description = null,
        email = null,
        phone = "5551234567",
        websiteUrl = null,
        socialLinks = SocialLinks(),
        address = null,
        geo = geo,
        geohash = geo?.let { "9xj64fk3s" },
        city = "Denver",
        state = "CO",
        country = "US",
        timezone = timezone,
        hours = hours,
        logoUrl = null,
        coverImageUrl = null,
        verificationStatus = verificationStatus,
        verificationMethod = null as BusinessVerificationMethod?,
        status = status,
        profileCompleteness = 50,
        createdAt = createdAt,
        updatedAt = null,
        publishedAt = null,
    )
}
