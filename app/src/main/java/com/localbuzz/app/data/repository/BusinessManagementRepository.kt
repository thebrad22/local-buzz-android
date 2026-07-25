package com.localbuzz.app.data.repository

import android.net.Uri
import com.localbuzz.app.data.datasource.business.BusinessContentAnalyticsSummary
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import java.time.Instant

/**
 * The single repository the business-management feature depends on.
 * Composes the existing read/create-capable `BusinessRepository`/
 * `EventRepository`/`SpecialRepository` (delegating to them wherever they
 * already cover an operation) with new datasources for everything they
 * don't: "my businesses" listing, business hours/location/status writes,
 * event/special edit-after-create/unpublish/duplicate/soft-delete, media
 * uploads, and analytics reads. See `BUSINESS_MANAGEMENT.md` for the full
 * design writeup, including why event/special *creation* is duplicated here
 * (client-generated deterministic IDs for idempotency) rather than calling
 * through to `EventRepository.createEvent`/`SpecialRepository.createSpecial`.
 */
interface BusinessManagementRepository {

    // ---- My Businesses ----

    suspend fun getMyBusinesses(uid: String): DomainResult<List<Business>>

    /** Every event owned by [businessId] whose status is in [statuses] — powers the dashboard's Draft/Published/Expired tabs, which need `draft`-status content that `EventRepository.getPublishedEventsForBusiness` (published-only) never returns. */
    suspend fun getEventsForBusiness(businessId: String, statuses: Set<EventStatus>, limit: Int = 50): DomainResult<List<Event>>

    suspend fun getSpecialsForBusiness(businessId: String, statuses: Set<SpecialStatus>, limit: Int = 50): DomainResult<List<Special>>

    // ---- Business registration / editing ----

    /** Registers a new business (delegates to `BusinessRepository.createBusiness`, already idempotent-adjacent since it's a one-shot owner action gated behind the Review step; a genuine network-retry duplicate here is a pre-existing, out-of-scope gap in that method, not one this chunk introduces). */
    suspend fun registerBusiness(
        ownerUid: String,
        name: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: com.localbuzz.app.domain.model.SocialLinks,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<String>

    /** Profile fields already covered by `BusinessRepository.updateBusinessProfile`. */
    suspend fun updateBusinessProfile(
        businessId: String,
        name: String? = null,
        description: String? = null,
        email: String? = null,
        phone: String? = null,
        websiteUrl: String? = null,
        socialLinks: com.localbuzz.app.domain.model.SocialLinks? = null,
        address: Address? = null,
        logoUrl: String? = null,
        coverImageUrl: String? = null,
    ): DomainResult<Unit>

    /** Category/location fields `updateBusinessProfile` doesn't cover. */
    suspend fun updateBusinessLocation(
        businessId: String,
        category: String? = null,
        address: Address? = null,
        geo: GeoLocation? = null,
        geohash: String? = null,
        city: String? = null,
        state: String? = null,
        country: String? = null,
        timezone: String? = null,
    ): DomainResult<Unit>

    suspend fun updateBusinessHours(businessId: String, hours: BusinessHours): DomainResult<Unit>

    suspend fun updateProfileCompleteness(businessId: String, score: Int): DomainResult<Unit>

    /** Clears `logoUrl`/`coverImageUrl` to `null` — `BusinessRepository.updateBusinessProfile`'s
     * write map only ever *sets* a new value (`logoUrl?.let { put(...) }`), so it cannot express
     * "remove the image" (APP_SPEC.md's registration Images step explicitly requires a Remove action). */
    suspend fun removeLogo(businessId: String): DomainResult<Unit>
    suspend fun removeCover(businessId: String): DomainResult<Unit>

    /** Blocked by `firestore.rules` today — see `INTEGRATION_REQUIREMENTS.md`. */
    suspend fun setBusinessStatus(businessId: String, status: BusinessStatus): DomainResult<Unit>

    // ---- Verification ----

    suspend fun submitVerificationRequest(
        businessId: String,
        requesterUid: String,
        method: com.localbuzz.app.domain.model.BusinessVerificationRequestMethod,
        businessEmail: String?,
        businessPhone: String?,
        evidenceStoragePath: String?,
        notes: String?,
    ): DomainResult<String>

    // ---- Media ----

    suspend fun uploadLogo(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String>
    suspend fun uploadCover(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String>
    suspend fun uploadEventImage(businessId: String, eventId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String>
    suspend fun uploadSpecialImage(businessId: String, specialId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String>
    suspend fun uploadVerificationDocument(businessId: String, requestId: String, localUri: Uri, mimeType: String, onProgress: (Float) -> Unit = {}): DomainResult<String>
    suspend fun deleteUploadedAsset(downloadUrl: String): DomainResult<Unit>

    // ---- Events ----

    /** [eventId] is a client-generated deterministic ID (see class doc) — reused verbatim on retry so a repeated call after a network interruption never creates a duplicate document. */
    suspend fun createEventDraft(
        eventId: String,
        ownerUid: String,
        businessId: String?,
        organizerName: String?,
        title: String,
        normalizedTitle: String,
        description: String?,
        category: EventCategory,
        imageUrl: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
        startAt: Instant,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        familyFriendly: Boolean?,
        ageRestriction: String?,
        capacity: Int?,
    ): DomainResult<Unit>

    suspend fun updateEvent(
        eventId: String,
        organizerName: String? = null,
        title: String? = null,
        normalizedTitle: String? = null,
        description: String? = null,
        category: EventCategory? = null,
        imageUrl: String? = null,
        venueName: String? = null,
        address: Address? = null,
        geo: GeoLocation? = null,
        geohash: String? = null,
        city: String? = null,
        state: String? = null,
        country: String? = null,
        timezone: String? = null,
        startAt: Instant? = null,
        endAt: Instant? = null,
        cost: Cost? = null,
        ticketUrl: String? = null,
        familyFriendly: Boolean? = null,
        ageRestriction: String? = null,
        capacity: Int? = null,
    ): DomainResult<Unit>

    suspend fun publishEvent(eventId: String): DomainResult<Unit>
    suspend fun unpublishEvent(eventId: String): DomainResult<Unit>
    suspend fun softDeleteEvent(eventId: String): DomainResult<Unit>

    /** Creates a new draft event ([newEventId], client-generated) pre-filled from [source], per [ContentLifecycle.canDuplicateEvent]. [ownerUid] is passed explicitly rather than read from [source] since `Event.ownerUid` is nullable on the domain model (externally-sourced events); duplication is only ever offered for the caller's own business content, so the caller always has a real, non-null uid on hand. */
    suspend fun duplicateEvent(newEventId: String, ownerUid: String, source: Event): DomainResult<Unit>

    // ---- Specials ----

    suspend fun createSpecialDraft(
        specialId: String,
        ownerUid: String,
        businessId: String,
        title: String,
        normalizedTitle: String,
        description: String?,
        imageUrl: String?,
        originalPrice: Double?,
        offerPrice: Double?,
        currency: String?,
        couponCode: String?,
        terms: String?,
        startsAt: Instant,
        expiresAt: Instant,
        redemptionUrl: String?,
        redemptionInstructions: String?,
        inStore: Boolean,
        online: Boolean,
        quantityCap: Int?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<Unit>

    suspend fun updateSpecial(
        specialId: String,
        title: String? = null,
        normalizedTitle: String? = null,
        description: String? = null,
        imageUrl: String? = null,
        originalPrice: Double? = null,
        offerPrice: Double? = null,
        currency: String? = null,
        couponCode: String? = null,
        terms: String? = null,
        startsAt: Instant? = null,
        expiresAt: Instant? = null,
        redemptionUrl: String? = null,
        redemptionInstructions: String? = null,
        inStore: Boolean? = null,
        online: Boolean? = null,
        quantityCap: Int? = null,
        address: Address? = null,
        geo: GeoLocation? = null,
        geohash: String? = null,
        city: String? = null,
        state: String? = null,
        country: String? = null,
        timezone: String? = null,
    ): DomainResult<Unit>

    suspend fun publishSpecial(specialId: String): DomainResult<Unit>
    suspend fun unpublishSpecial(specialId: String): DomainResult<Unit>
    suspend fun softDeleteSpecial(specialId: String): DomainResult<Unit>
    suspend fun duplicateSpecial(newSpecialId: String, source: Special): DomainResult<Unit>

    // ---- Analytics ----

    suspend fun getContentAnalytics(entityType: String, entityId: String, now: Instant): DomainResult<BusinessContentAnalyticsSummary>
}
