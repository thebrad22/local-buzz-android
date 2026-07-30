package com.localbuzz.app.feature.business

import android.net.Uri
import com.localbuzz.app.data.datasource.business.BusinessContentAnalyticsSummary
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationMethod
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import com.localbuzz.app.domain.usecase.business.BusinessCategory
import com.localbuzz.app.feature.business.register.BusinessRegistrationPointer
import com.localbuzz.app.feature.business.register.BusinessRegistrationPointerStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import java.time.Instant

fun testBusiness(
    id: String = "business-1",
    ownerUid: String = "uid-1",
    managerUids: List<String> = emptyList(),
    name: String = "Joe's Diner",
    category: String = BusinessCategory.FOOD.value,
    status: BusinessStatus = BusinessStatus.DRAFT,
    verificationStatus: BusinessVerificationStatus = BusinessVerificationStatus.UNVERIFIED,
    address: Address? = null,
    hours: BusinessHours? = null,
    logoUrl: String? = null,
    coverImageUrl: String? = null,
    updatedAt: Instant? = Instant.EPOCH,
) = Business(
    id = id, schemaVersion = 1, ownerUid = ownerUid, managerUids = managerUids, name = name,
    normalizedName = name.lowercase(), slug = name.lowercase().replace(" ", "-"), category = category,
    description = null, email = null, phone = null, websiteUrl = null, socialLinks = SocialLinks(),
    address = address, geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
    hours = hours, logoUrl = logoUrl, coverImageUrl = coverImageUrl, verificationStatus = verificationStatus,
    verificationMethod = null, status = status, profileCompleteness = 0,
    createdAt = Instant.EPOCH, updatedAt = updatedAt, publishedAt = null,
)

fun testEvent(
    id: String = "event-1",
    ownerUid: String? = "uid-1",
    businessId: String? = "business-1",
    title: String = "Farmers Market",
    status: EventStatus = EventStatus.DRAFT,
    startAt: Instant = Instant.parse("2026-08-01T18:00:00Z"),
) = Event(
    id = id, schemaVersion = 1, ownerUid = ownerUid, businessId = businessId, organizerName = null,
    title = title, normalizedTitle = title.lowercase(), description = null, category = EventCategory.FOOD,
    imageUrl = null, venueName = null, address = null, geo = null, geohash = null, city = null, state = null,
    country = null, timezone = null, startAt = startAt, endAt = null, recurrence = null, cost = Cost(com.localbuzz.app.domain.model.CostType.FREE),
    ticketUrl = null, familyFriendly = true, ageRestriction = null, capacity = null, sourceType = SourceType.BUSINESS,
    sourceUrl = null, sourceName = null, sourceRetrievedAt = null, sourceConfidence = null,
    verificationStatus = EventVerificationStatus.UNVERIFIED, status = status, sponsored = false, popularityScore = 0.0,
    createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, publishedAt = null, cancelledAt = null,
)

fun testSpecial(
    id: String = "special-1",
    ownerUid: String = "uid-1",
    businessId: String = "business-1",
    title: String = "Happy Hour",
    status: SpecialStatus = SpecialStatus.DRAFT,
    startsAt: Instant = Instant.parse("2026-08-01T18:00:00Z"),
    expiresAt: Instant = Instant.parse("2026-08-01T20:00:00Z"),
) = Special(
    id = id, schemaVersion = 1, ownerUid = ownerUid, businessId = businessId, title = title,
    normalizedTitle = title.lowercase(), description = null, imageUrl = null, originalPrice = 20.0, offerPrice = 10.0,
    currency = "USD", couponCode = null, terms = null, startsAt = startsAt, expiresAt = expiresAt,
    redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false, quantityCap = null,
    address = null, geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
    status = status, sponsored = false, popularityScore = 0.0, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, publishedAt = null,
)

/**
 * A single configurable fake for the entire (large) [BusinessManagementRepository]
 * interface — every method defaults to a successful, side-effect-free result;
 * tests override only the `var`s/queues they care about. Declared once,
 * non-private, in the shared `feature.business` package so every ViewModel
 * test (in its own subpackage) can reuse it without a JVM class-redeclaration
 * collision (see `PROJECT_STATE.md`'s Chunk 2 bug #3 for why that matters).
 */
class FakeBusinessManagementRepository : BusinessManagementRepository {
    var myBusinessesResult: DomainResult<List<Business>> = DomainResult.Success(emptyList())
    var eventsForBusinessResult: DomainResult<List<Event>> = DomainResult.Success(emptyList())
    var specialsForBusinessResult: DomainResult<List<Special>> = DomainResult.Success(emptyList())
    var registerBusinessResult: DomainResult<String> = DomainResult.Success("business-1")
    var updateBusinessProfileResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updateBusinessLocationResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updateBusinessHoursResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var setBusinessStatusResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var submitVerificationRequestResult: DomainResult<String> = DomainResult.Success("request-1")
    var uploadResult: DomainResult<String> = DomainResult.Success("https://example.com/image.jpg")
    var createEventDraftResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updateEventResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var publishEventResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var unpublishEventResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var softDeleteEventResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var duplicateEventResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var createSpecialDraftResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updateSpecialResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var publishSpecialResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var unpublishSpecialResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var softDeleteSpecialResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var duplicateSpecialResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var contentAnalyticsResult: DomainResult<BusinessContentAnalyticsSummary> =
        DomainResult.Success(BusinessContentAnalyticsSummary("event", "event-1"))

    val createEventDraftCalls = mutableListOf<String>()
    val duplicateEventCalls = mutableListOf<String>()
    val publishEventCalls = mutableListOf<String>()
    val softDeleteEventCalls = mutableListOf<String>()
    val submitVerificationRequestCalls = mutableListOf<BusinessVerificationRequestMethod>()

    override suspend fun getMyBusinesses(uid: String) = myBusinessesResult
    override suspend fun getEventsForBusiness(businessId: String, statuses: Set<EventStatus>, limit: Int) = eventsForBusinessResult
    override suspend fun getSpecialsForBusiness(businessId: String, statuses: Set<SpecialStatus>, limit: Int) = specialsForBusinessResult

    override suspend fun registerBusiness(
        ownerUid: String, name: String, category: String, description: String?, email: String?, phone: String?,
        websiteUrl: String?, socialLinks: SocialLinks, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?,
    ) = registerBusinessResult

    override suspend fun updateBusinessProfile(
        businessId: String, name: String?, description: String?, email: String?, phone: String?, websiteUrl: String?,
        socialLinks: SocialLinks?, address: Address?, logoUrl: String?, coverImageUrl: String?,
    ) = updateBusinessProfileResult

    override suspend fun updateBusinessLocation(
        businessId: String, category: String?, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?,
    ) = updateBusinessLocationResult

    override suspend fun updateBusinessHours(businessId: String, hours: BusinessHours) = updateBusinessHoursResult
    override suspend fun updateProfileCompleteness(businessId: String, score: Int) = DomainResult.Success(Unit)
    override suspend fun removeLogo(businessId: String) = DomainResult.Success(Unit)
    override suspend fun removeCover(businessId: String) = DomainResult.Success(Unit)
    override suspend fun setBusinessStatus(businessId: String, status: BusinessStatus) = setBusinessStatusResult

    override suspend fun submitVerificationRequest(
        businessId: String, requesterUid: String, method: BusinessVerificationRequestMethod, businessEmail: String?,
        businessPhone: String?, evidenceStoragePath: String?, notes: String?,
    ): DomainResult<String> {
        submitVerificationRequestCalls += method
        return submitVerificationRequestResult
    }

    override suspend fun uploadLogo(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit) = uploadResult
    override suspend fun uploadCover(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit) = uploadResult
    override suspend fun uploadEventImage(businessId: String, eventId: String, localImageUri: Uri, onProgress: (Float) -> Unit) = uploadResult
    override suspend fun uploadSpecialImage(businessId: String, specialId: String, localImageUri: Uri, onProgress: (Float) -> Unit) = uploadResult
    override suspend fun uploadVerificationDocument(businessId: String, requestId: String, localUri: Uri, mimeType: String, onProgress: (Float) -> Unit) = uploadResult
    override suspend fun deleteUploadedAsset(downloadUrl: String) = DomainResult.Success(Unit)

    override suspend fun createEventDraft(
        eventId: String, ownerUid: String, businessId: String?, organizerName: String?, title: String,
        normalizedTitle: String, description: String?, category: EventCategory, imageUrl: String?, venueName: String?,
        address: Address?, geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?,
        timezone: String?, startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?, familyFriendly: Boolean?,
        ageRestriction: String?, capacity: Int?,
    ): DomainResult<Unit> {
        createEventDraftCalls += eventId
        return createEventDraftResult
    }

    override suspend fun updateEvent(
        eventId: String, organizerName: String?, title: String?, normalizedTitle: String?, description: String?,
        category: EventCategory?, imageUrl: String?, venueName: String?, address: Address?, geo: GeoLocation?,
        geohash: String?, city: String?, state: String?, country: String?, timezone: String?, startAt: Instant?,
        endAt: Instant?, cost: Cost?, ticketUrl: String?, familyFriendly: Boolean?, ageRestriction: String?, capacity: Int?,
    ) = updateEventResult

    override suspend fun publishEvent(eventId: String): DomainResult<Unit> {
        publishEventCalls += eventId
        return publishEventResult
    }

    override suspend fun unpublishEvent(eventId: String) = unpublishEventResult

    override suspend fun softDeleteEvent(eventId: String): DomainResult<Unit> {
        softDeleteEventCalls += eventId
        return softDeleteEventResult
    }

    override suspend fun duplicateEvent(newEventId: String, ownerUid: String, source: Event): DomainResult<Unit> {
        duplicateEventCalls += newEventId
        return duplicateEventResult
    }

    override suspend fun createSpecialDraft(
        specialId: String, ownerUid: String, businessId: String, title: String, normalizedTitle: String,
        description: String?, imageUrl: String?, originalPrice: Double?, offerPrice: Double?, currency: String?,
        couponCode: String?, terms: String?, startsAt: Instant, expiresAt: Instant, redemptionUrl: String?,
        redemptionInstructions: String?, inStore: Boolean, online: Boolean, quantityCap: Int?, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?,
    ) = createSpecialDraftResult

    override suspend fun updateSpecial(
        specialId: String, title: String?, normalizedTitle: String?, description: String?, imageUrl: String?,
        originalPrice: Double?, offerPrice: Double?, currency: String?, couponCode: String?, terms: String?,
        startsAt: Instant?, expiresAt: Instant?, redemptionUrl: String?, redemptionInstructions: String?,
        inStore: Boolean?, online: Boolean?, quantityCap: Int?, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?,
    ) = updateSpecialResult

    override suspend fun publishSpecial(specialId: String) = publishSpecialResult
    override suspend fun unpublishSpecial(specialId: String) = unpublishSpecialResult
    override suspend fun softDeleteSpecial(specialId: String) = softDeleteSpecialResult
    override suspend fun duplicateSpecial(newSpecialId: String, source: Special) = duplicateSpecialResult
    override suspend fun getContentAnalytics(entityType: String, entityId: String, now: Instant) = contentAnalyticsResult
}

class FakeBusinessRepository : BusinessRepository {
    var businessResult: DomainResult<Business> = DomainResult.Success(testBusiness())
    var activeEventsResult: DomainResult<List<Event>> = DomainResult.Success(emptyList())
    var activeSpecialsResult: DomainResult<List<Special>> = DomainResult.Success(emptyList())

    override suspend fun getBusiness(businessId: String) = businessResult
    override fun observeBusiness(businessId: String): Flow<DomainResult<CachedValue<Business>>> = error("not needed")
    override suspend fun getActiveEventsForBusiness(businessId: String, limit: Int) = activeEventsResult
    override suspend fun getActiveSpecialsForBusiness(businessId: String, limit: Int) = activeSpecialsResult

    override suspend fun createBusiness(
        ownerUid: String, name: String, normalizedName: String, slug: String, category: String, description: String?,
        email: String?, phone: String?, websiteUrl: String?, socialLinks: SocialLinks, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?,
    ): DomainResult<String> = DomainResult.Success("business-1")

    override suspend fun createDiscoveredBusiness(
        ownerUid: String, name: String, normalizedName: String, slug: String, category: String, description: String?,
        email: String?, phone: String?, websiteUrl: String?, geo: GeoLocation, geohash: String,
        city: String?, state: String?, country: String?, sourceUrl: String, sourceName: String, confidence: Double,
        hours: BusinessHours?,
    ): DomainResult<String> = DomainResult.Success("business-1")

    override suspend fun updateBusinessProfile(
        businessId: String, name: String?, description: String?, email: String?, phone: String?, websiteUrl: String?,
        socialLinks: SocialLinks?, address: Address?, logoUrl: String?, coverImageUrl: String?,
    ): DomainResult<Unit> = DomainResult.Success(Unit)

    override suspend fun queryActiveBusinessesNear(
        centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: String?, limit: Int,
    ) = error("not needed")

    override suspend fun submitVerificationRequest(
        businessId: String, requesterUid: String, method: BusinessVerificationRequestMethod, businessEmail: String?,
        businessPhone: String?, evidenceStoragePath: String?, notes: String?,
    ): DomainResult<String> = DomainResult.Success("request-1")
}

class FakeEventRepository : EventRepository {
    var eventResult: DomainResult<Event> = DomainResult.Success(testEvent())

    override suspend fun getEvent(eventId: String) = eventResult
    override fun observeEvent(eventId: String): Flow<DomainResult<CachedValue<Event>>> = error("not needed")
    override suspend fun getSimilarEvents(eventId: String, category: EventCategory, centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = error("not needed")
    override suspend fun getPublishedEventsForBusiness(businessId: String, limit: Int) = DomainResult.Success(emptyList<Event>())

    override suspend fun createEvent(
        ownerUid: String, businessId: String?, organizerName: String?, title: String, normalizedTitle: String,
        description: String?, category: EventCategory, imageUrl: String?, venueName: String?, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?,
        startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?, familyFriendly: Boolean?,
        ageRestriction: String?, capacity: Int?,
    ): DomainResult<String> = DomainResult.Success("event-1")

    override suspend fun createDiscoveredEvent(
        ownerUid: String, title: String, normalizedTitle: String, description: String?, category: EventCategory,
        organizerName: String?, venueName: String?, geo: GeoLocation, geohash: String, city: String?, state: String?,
        country: String?, startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?,
        sourceUrl: String, sourceName: String, confidence: Double,
    ): DomainResult<String> = DomainResult.Success("event-1")

    override suspend fun publishEvent(eventId: String) = DomainResult.Success(Unit)
    override suspend fun cancelEvent(eventId: String) = DomainResult.Success(Unit)
    override suspend fun queryPublishedEventsNear(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: EventCategory?, limit: Int) = error("not needed")
}

class FakeSpecialRepository : SpecialRepository {
    var specialResult: DomainResult<Special> = DomainResult.Success(testSpecial())

    override suspend fun getSpecial(specialId: String) = specialResult
    override fun observeSpecial(specialId: String): Flow<DomainResult<CachedValue<Special>>> = error("not needed")
    override suspend fun getSimilarSpecials(specialId: String, centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = error("not needed")
    override suspend fun getPublishedSpecialsForBusiness(businessId: String, limit: Int) = DomainResult.Success(emptyList<Special>())

    override suspend fun createSpecial(
        ownerUid: String, businessId: String, title: String, normalizedTitle: String, description: String?,
        imageUrl: String?, originalPrice: Double?, offerPrice: Double?, currency: String?, couponCode: String?,
        terms: String?, startsAt: Instant, expiresAt: Instant, redemptionUrl: String?, redemptionInstructions: String?,
        inStore: Boolean, online: Boolean, quantityCap: Int?, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?,
    ): DomainResult<String> = DomainResult.Success("special-1")

    override suspend fun publishSpecial(specialId: String) = DomainResult.Success(Unit)
    override suspend fun queryPublishedSpecialsNear(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) = error("not needed")
}

class FakeAuthRepository(private val uid: String? = "uid-1") : AuthRepository {
    override fun observeAuthState(): Flow<AuthState> = MutableSharedFlow()
    override suspend fun registerWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithGoogle(googleIdToken: String) = error("not needed")
    override suspend fun sendEmailVerification() = error("not needed")
    override suspend fun reloadCurrentUser() = error("not needed")
    override suspend fun sendPasswordReset(email: String) = error("not needed")
    override suspend fun signOut() = error("not needed")
    override suspend fun deleteAccount() = error("not needed")
    override suspend fun reauthenticateWithEmail(email: String, password: String) = error("not needed")
    override suspend fun reauthenticateWithGoogle(googleIdToken: String) = error("not needed")
    override fun currentUser(): AuthUser? = uid?.let {
        AuthUser(uid = it, email = "owner@example.com", isEmailVerified = true, displayName = null, photoUrl = null, signInMethods = emptySet())
    }
}

class FakeGeocodingRepository : GeocodingRepository {
    var resolveManualResult: LocationSelection? = null

    override suspend fun search(query: String) = DomainResult.Success(emptyList<LocationSelection>())
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?) = resolveManualResult
    override suspend fun reverseGeocode(geo: GeoLocation): LocationSelection? = null
}

class FakeBusinessRegistrationPointerStore : BusinessRegistrationPointerStore {
    var stored: BusinessRegistrationPointer? = null
    val savedCalls = mutableListOf<Pair<String, Int>>()

    override suspend fun save(uid: String, businessId: String, step: Int) {
        stored = BusinessRegistrationPointer(businessId, step)
        savedCalls += businessId to step
    }

    override suspend fun load(uid: String): BusinessRegistrationPointer? = stored
    override suspend fun clear(uid: String) { stored = null }
}
