package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.dto.BusinessDto
import com.localbuzz.app.data.mapper.businessCreateMap
import com.localbuzz.app.data.mapper.businessProfileUpdateMap
import com.localbuzz.app.data.mapper.businessVerificationRequestCreateMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.repository.BusinessRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class BusinessRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : BusinessRepository {

    override suspend fun getBusiness(businessId: String): DomainResult<Business> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.businessDoc(businessId)).get().await()
            snapshot.toObject(BusinessDto::class.java)!!.toDomain()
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
    ): DomainResult<List<Business>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val collection = firestoreLazy.get().collection(FirestorePaths.BUSINESSES)
        val applyFilters: (Query) -> Query = { query -> query.whereEqualTo("status", BusinessStatus.ACTIVE.value) }
        val documents = GeoQueryExecutor.queryWithinRadius(collection, applyFilters, centerLatitude, centerLongitude, radiusMiles)
        documents.mapNotNull { it.toObject(BusinessDto::class.java)?.toDomain() }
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
}
