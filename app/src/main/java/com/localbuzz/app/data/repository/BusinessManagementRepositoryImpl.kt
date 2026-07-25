package com.localbuzz.app.data.repository

import android.net.Uri
import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.business.BusinessAnalyticsDataSource
import com.localbuzz.app.data.datasource.business.BusinessContentAnalyticsSummary
import com.localbuzz.app.data.datasource.business.BusinessMediaDataSource
import com.localbuzz.app.data.datasource.business.MyBusinessesDataSource
import com.localbuzz.app.data.datasource.business.businessHoursUpdateMap
import com.localbuzz.app.data.datasource.business.businessLocationUpdateMap
import com.localbuzz.app.data.datasource.business.businessProfileCompletenessMap
import com.localbuzz.app.data.datasource.business.businessStatusTransitionMap
import com.localbuzz.app.data.datasource.business.eventSoftDeleteMap
import com.localbuzz.app.data.datasource.business.eventUnpublishMap
import com.localbuzz.app.data.datasource.business.eventUpdateMap
import com.localbuzz.app.data.datasource.business.specialSoftDeleteMap
import com.localbuzz.app.data.datasource.business.specialUnpublishMap
import com.localbuzz.app.data.datasource.business.specialUpdateMap
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.mapper.eventCreateMap
import com.localbuzz.app.data.mapper.eventPublishMap
import com.localbuzz.app.data.mapper.specialCreateMap
import com.localbuzz.app.data.mapper.specialPublishMap
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.data.dto.EventDto
import com.localbuzz.app.data.dto.SpecialDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.usecase.business.EventFormValidation
import com.localbuzz.app.domain.usecase.business.SpecialFormValidation
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import java.time.Instant
import javax.inject.Inject

class BusinessManagementRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
    private val businessRepository: BusinessRepository,
    private val myBusinessesDataSource: MyBusinessesDataSource,
    private val businessMediaDataSource: BusinessMediaDataSource,
    private val businessAnalyticsDataSource: BusinessAnalyticsDataSource,
) : BusinessManagementRepository {

    override suspend fun getMyBusinesses(uid: String): DomainResult<List<Business>> =
        myBusinessesDataSource.getBusinessesFor(uid)

    override suspend fun getEventsForBusiness(businessId: String, statuses: Set<EventStatus>, limit: Int): DomainResult<List<Event>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            if (statuses.isEmpty()) return@firestoreCall emptyList()
            val snapshot = firestoreLazy.get().collection(FirestorePaths.EVENTS)
                .whereEqualTo("businessId", businessId)
                .whereIn("status", statuses.map { it.value })
                .limit(limit.toLong())
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toObject(EventDto::class.java)?.toDomain() }
        }

    override suspend fun getSpecialsForBusiness(businessId: String, statuses: Set<SpecialStatus>, limit: Int): DomainResult<List<Special>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            if (statuses.isEmpty()) return@firestoreCall emptyList()
            val snapshot = firestoreLazy.get().collection(FirestorePaths.SPECIALS)
                .whereEqualTo("businessId", businessId)
                .whereIn("status", statuses.map { it.value })
                .limit(limit.toLong())
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toObject(SpecialDto::class.java)?.toDomain() }
        }

    // ---- Business registration / editing ----

    override suspend fun registerBusiness(
        ownerUid: String,
        name: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: SocialLinks,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<String> {
        val normalizedName = name.trim().lowercase()
        val slug = normalizedName.replace(Regex("[^a-z0-9]+"), "-").trim('-')
        return businessRepository.createBusiness(
            ownerUid, name, normalizedName, slug, category, description, email, phone, websiteUrl,
            socialLinks, address, geo, geohash, city, state, country, timezone,
        )
    }

    override suspend fun updateBusinessProfile(
        businessId: String,
        name: String?,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: SocialLinks?,
        address: Address?,
        logoUrl: String?,
        coverImageUrl: String?,
    ): DomainResult<Unit> = businessRepository.updateBusinessProfile(
        businessId, name, description, email, phone, websiteUrl, socialLinks, address, logoUrl, coverImageUrl,
    )

    override suspend fun updateBusinessLocation(
        businessId: String,
        category: String?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = businessLocationUpdateMap(category, address, geo, geohash, city, state, country, timezone)
        firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(map).await()
    }

    override suspend fun updateBusinessHours(businessId: String, hours: BusinessHours): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(businessHoursUpdateMap(hours)).await()
        }

    override suspend fun updateProfileCompleteness(businessId: String, score: Int): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(businessProfileCompletenessMap(score)).await()
        }

    override suspend fun removeLogo(businessId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val map = mapOf("logoUrl" to null, "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
            firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(map).await()
        }

    override suspend fun removeCover(businessId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val map = mapOf("coverImageUrl" to null, "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
            firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(map).await()
        }

    override suspend fun setBusinessStatus(businessId: String, status: BusinessStatus): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(businessStatusTransitionMap(status)).await()
        }

    // ---- Verification ----

    override suspend fun submitVerificationRequest(
        businessId: String,
        requesterUid: String,
        method: BusinessVerificationRequestMethod,
        businessEmail: String?,
        businessPhone: String?,
        evidenceStoragePath: String?,
        notes: String?,
    ): DomainResult<String> = businessRepository.submitVerificationRequest(
        businessId, requesterUid, method, businessEmail, businessPhone, evidenceStoragePath, notes,
    )

    // ---- Media ----

    override suspend fun uploadLogo(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit): DomainResult<String> =
        businessMediaDataSource.uploadLogo(businessId, localImageUri, onProgress)

    override suspend fun uploadCover(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit): DomainResult<String> =
        businessMediaDataSource.uploadCover(businessId, localImageUri, onProgress)

    override suspend fun uploadEventImage(businessId: String, eventId: String, localImageUri: Uri, onProgress: (Float) -> Unit): DomainResult<String> =
        businessMediaDataSource.uploadEventImage(businessId, eventId, localImageUri, onProgress)

    override suspend fun uploadSpecialImage(businessId: String, specialId: String, localImageUri: Uri, onProgress: (Float) -> Unit): DomainResult<String> =
        businessMediaDataSource.uploadSpecialImage(businessId, specialId, localImageUri, onProgress)

    override suspend fun uploadVerificationDocument(
        businessId: String,
        requestId: String,
        localUri: Uri,
        mimeType: String,
        onProgress: (Float) -> Unit,
    ): DomainResult<String> = businessMediaDataSource.uploadVerificationDocument(businessId, requestId, localUri, mimeType, onProgress)

    override suspend fun deleteUploadedAsset(downloadUrl: String): DomainResult<Unit> =
        businessMediaDataSource.deleteByDownloadUrl(downloadUrl)

    // ---- Events ----

    override suspend fun createEventDraft(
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
    ): DomainResult<Unit> {
        val errors = EventFormValidation.validate(title, description, startAt, endAt, cost, ticketUrl, capacity)
        if (errors.isNotEmpty()) return DomainResult.Failure(DomainError.Validation(errors.joinToString("; ")))

        return firestoreCall(firebaseAvailability, dispatcherProvider) {
            val map = eventCreateMap(
                ownerUid, businessId, organizerName, title, normalizedTitle, description, category, imageUrl,
                venueName, address, geo, geohash, city, state, country, timezone, startAt, endAt, cost,
                ticketUrl, familyFriendly, ageRestriction, capacity,
            )
            // Client-generated deterministic ID + .set() (not .add()/auto-id) is this
            // chunk's idempotency mechanism: a retried call after a network
            // interruption reuses the same eventId and just re-writes identical
            // data, rather than creating a second document. See BUSINESS_MANAGEMENT.md.
            firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).set(map).await()
        }
    }

    override suspend fun updateEvent(
        eventId: String,
        organizerName: String?,
        title: String?,
        normalizedTitle: String?,
        description: String?,
        category: EventCategory?,
        imageUrl: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
        startAt: Instant?,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        familyFriendly: Boolean?,
        ageRestriction: String?,
        capacity: Int?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = eventUpdateMap(
            organizerName, title, normalizedTitle, description, category, imageUrl, venueName, address,
            geo, geohash, city, state, country, timezone, startAt, endAt, cost, ticketUrl, familyFriendly,
            ageRestriction, capacity,
        )
        firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).update(map).await()
    }

    override suspend fun publishEvent(eventId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).update(eventPublishMap()).await()
        }

    override suspend fun unpublishEvent(eventId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).update(eventUnpublishMap()).await()
        }

    override suspend fun softDeleteEvent(eventId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).update(eventSoftDeleteMap()).await()
        }

    override suspend fun duplicateEvent(newEventId: String, ownerUid: String, source: Event): DomainResult<Unit> =
        createEventDraft(
            eventId = newEventId, ownerUid = ownerUid, businessId = source.businessId, organizerName = source.organizerName,
            title = source.title, normalizedTitle = source.normalizedTitle, description = source.description,
            category = source.category, imageUrl = source.imageUrl, venueName = source.venueName, address = source.address,
            geo = source.geo, geohash = source.geohash, city = source.city, state = source.state, country = source.country,
            timezone = source.timezone, startAt = source.startAt, endAt = source.endAt, cost = source.cost,
            ticketUrl = source.ticketUrl, familyFriendly = source.familyFriendly, ageRestriction = source.ageRestriction,
            capacity = source.capacity,
        )

    // ---- Specials ----

    override suspend fun createSpecialDraft(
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
    ): DomainResult<Unit> {
        val errors = SpecialFormValidation.validate(
            title, description, startsAt, expiresAt, originalPrice, offerPrice, couponCode,
            redemptionUrl, quantityCap, inStore, online,
        )
        if (errors.isNotEmpty()) return DomainResult.Failure(DomainError.Validation(errors.joinToString("; ")))

        return firestoreCall(firebaseAvailability, dispatcherProvider) {
            val map = specialCreateMap(
                ownerUid, businessId, title, normalizedTitle, description, imageUrl, originalPrice, offerPrice,
                currency, couponCode, terms, startsAt, expiresAt, redemptionUrl, redemptionInstructions,
                inStore, online, quantityCap, address, geo, geohash, city, state, country, timezone,
            )
            firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).set(map).await()
        }
    }

    override suspend fun updateSpecial(
        specialId: String,
        title: String?,
        normalizedTitle: String?,
        description: String?,
        imageUrl: String?,
        originalPrice: Double?,
        offerPrice: Double?,
        currency: String?,
        couponCode: String?,
        terms: String?,
        startsAt: Instant?,
        expiresAt: Instant?,
        redemptionUrl: String?,
        redemptionInstructions: String?,
        inStore: Boolean?,
        online: Boolean?,
        quantityCap: Int?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = specialUpdateMap(
            title, normalizedTitle, description, imageUrl, originalPrice, offerPrice, currency, couponCode,
            terms, startsAt, expiresAt, redemptionUrl, redemptionInstructions, inStore, online, quantityCap,
            address, geo, geohash, city, state, country, timezone,
        )
        firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).update(map).await()
    }

    override suspend fun publishSpecial(specialId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).update(specialPublishMap()).await()
        }

    override suspend fun unpublishSpecial(specialId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).update(specialUnpublishMap()).await()
        }

    override suspend fun softDeleteSpecial(specialId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).update(specialSoftDeleteMap()).await()
        }

    override suspend fun duplicateSpecial(newSpecialId: String, source: Special): DomainResult<Unit> =
        createSpecialDraft(
            specialId = newSpecialId, ownerUid = source.ownerUid, businessId = source.businessId, title = source.title,
            normalizedTitle = source.normalizedTitle, description = source.description, imageUrl = source.imageUrl,
            originalPrice = source.originalPrice, offerPrice = source.offerPrice, currency = source.currency,
            couponCode = source.couponCode, terms = source.terms, startsAt = source.startsAt, expiresAt = source.expiresAt,
            redemptionUrl = source.redemptionUrl, redemptionInstructions = source.redemptionInstructions,
            inStore = source.inStore, online = source.online, quantityCap = source.quantityCap, address = source.address,
            geo = source.geo, geohash = source.geohash, city = source.city, state = source.state, country = source.country,
            timezone = source.timezone,
        )

    // ---- Analytics ----

    override suspend fun getContentAnalytics(entityType: String, entityId: String, now: Instant): DomainResult<BusinessContentAnalyticsSummary> =
        businessAnalyticsDataSource.getSummary(entityType, entityId, now)
}
