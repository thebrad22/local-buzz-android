package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.BusinessDto
import com.localbuzz.app.data.mapper.businessClaimMap
import com.localbuzz.app.data.mapper.businessCreateMap
import com.localbuzz.app.data.mapper.businessProfileUpdateMap
import com.localbuzz.app.data.mapper.businessVerificationRequestCreateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.error.getOrNull
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Instant
import javax.inject.Inject

class BusinessRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
    private val eventRepository: EventRepository,
    private val specialRepository: SpecialRepository,
) : BusinessRepository {

    override suspend fun getBusiness(businessId: String): DomainResult<Business> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).get().await()
            snapshot.toObject(BusinessDto::class.java)!!.toDomain()
        }

    override fun observeBusiness(businessId: String): Flow<DomainResult<CachedValue<Business>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).snapshotFlow()
                .map { snapshot -> CachedValue(snapshot.toObject(BusinessDto::class.java)!!.toDomain(), snapshot.metadata.isFromCache) }
        }

    override suspend fun createBusiness(
        ownerUid: String,
        name: String,
        normalizedName: String,
        slug: String,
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
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = businessCreateMap(
            ownerUid, name, normalizedName, slug, category, description, email, phone, websiteUrl,
            socialLinks, address, geo, geohash, city, state, country, timezone,
        )
        val reference = firestoreLazy.get().collection(FirestorePaths.BUSINESSES).document()
        reference.set(map).await()
        reference.id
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
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = businessProfileUpdateMap(name, description, email, phone, websiteUrl, socialLinks, address, logoUrl, coverImageUrl)
        firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).update(map).await()
    }

    override suspend fun queryActiveBusinessesNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: String?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Business>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val collection = firestoreLazy.get().collection(FirestorePaths.BUSINESSES)
        val applyFilters: (Query) -> Query = { query ->
            // `unclaimed` (Admin-SDK-written, `discoverExternalBusinesses` --
            // `BUSINESS_DISCOVERY.md`) flows through the exact same query as
            // `active` so a discovered business surfaces in Home/Explore's
            // "Recommended near you" the same way any other business does --
            // no separate fetch, no `HomeFeedRanker` special-casing.
            val statusFiltered = query.whereIn("status", listOf(BusinessStatus.ACTIVE.value, BusinessStatus.UNCLAIMED.value))
            if (category != null) statusFiltered.whereEqualTo("category", category) else statusFiltered
        }
        val page = GeoQueryExecutor.queryWithinRadius(collection, applyFilters, centerLatitude, centerLongitude, radiusMiles, limit)
        val matches = page.matches.mapNotNull { match ->
            match.document.toObject(BusinessDto::class.java)?.toDomain()?.let { NearbyMatch(it, match.distanceMiles) }
        }
        NearbyQueryPage(matches, page.isFromCache)
    }

    override suspend fun claimBusiness(businessId: String, claimingUid: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val ref = firestoreLazy.get().document(FirestorePaths.businessDoc(businessId))
            firestoreLazy.get().runTransaction { transaction ->
                val snapshot = transaction.get(ref)
                if (!snapshot.exists()) {
                    throw FirebaseFirestoreException("Business not found", FirebaseFirestoreException.Code.NOT_FOUND)
                }
                val status = snapshot.getString("status")
                val ownerUid = snapshot.getString("ownerUid")
                if (status != BusinessStatus.UNCLAIMED.value || ownerUid != "") {
                    // Matches `firestore.rules`' claim-transition precondition exactly --
                    // already claimed (by this user racing themselves, or by someone else).
                    throw FirebaseFirestoreException("Business is no longer unclaimed", FirebaseFirestoreException.Code.ABORTED)
                }
                transaction.update(ref, businessClaimMap(claimingUid))
                null
            }.await()
            Unit
        }

    override suspend fun submitVerificationRequest(
        businessId: String,
        requesterUid: String,
        method: BusinessVerificationRequestMethod,
        businessEmail: String?,
        businessPhone: String?,
        evidenceStoragePath: String?,
        notes: String?,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = businessVerificationRequestCreateMap(
            businessId, requesterUid, method, businessEmail, businessPhone, evidenceStoragePath, notes,
        )
        val reference = firestoreLazy.get().collection(FirestorePaths.BUSINESS_VERIFICATION_REQUESTS).document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun getActiveEventsForBusiness(businessId: String, limit: Int): DomainResult<List<Event>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val now = Instant.now()
            val published = eventRepository.getPublishedEventsForBusiness(businessId, limit).getOrNull().orEmpty()
            published.filter { it.endAt?.isAfter(now) ?: it.startAt.isAfter(now) }
        }

    override suspend fun getActiveSpecialsForBusiness(businessId: String, limit: Int): DomainResult<List<Special>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val now = Instant.now()
            val published = specialRepository.getPublishedSpecialsForBusiness(businessId, limit).getOrNull().orEmpty()
            published.filter { it.expiresAt.isAfter(now) }
        }
}
