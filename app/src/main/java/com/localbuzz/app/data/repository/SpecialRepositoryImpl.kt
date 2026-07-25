package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.SpecialDto
import com.localbuzz.app.data.mapper.specialCreateMap
import com.localbuzz.app.data.mapper.specialPublishMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.domain.repository.SpecialRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Instant
import javax.inject.Inject

class SpecialRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : SpecialRepository {

    override suspend fun getSpecial(specialId: String): DomainResult<Special> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).get().await()
            snapshot.toObject(SpecialDto::class.java)!!.toDomain()
        }

    override fun observeSpecial(specialId: String): Flow<DomainResult<CachedValue<Special>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).snapshotFlow()
                .map { snapshot -> CachedValue(snapshot.toObject(SpecialDto::class.java)!!.toDomain(), snapshot.metadata.isFromCache) }
        }

    override suspend fun createSpecial(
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
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = specialCreateMap(
            ownerUid, businessId, title, normalizedTitle, description, imageUrl, originalPrice, offerPrice,
            currency, couponCode, terms, startsAt, expiresAt, redemptionUrl, redemptionInstructions,
            inStore, online, quantityCap, address, geo, geohash, city, state, country, timezone,
        )
        val reference = firestoreLazy.get().collection(FirestorePaths.SPECIALS).document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun publishSpecial(specialId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.specialDoc(specialId)).update(specialPublishMap()).await()
        }

    override suspend fun queryPublishedSpecialsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Special>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val collection = firestoreLazy.get().collection(FirestorePaths.SPECIALS)
        val applyFilters: (Query) -> Query = { query -> query.whereEqualTo("status", SpecialStatus.PUBLISHED.value) }
        val page = GeoQueryExecutor.queryWithinRadius(collection, applyFilters, centerLatitude, centerLongitude, radiusMiles, limit)
        val matches = page.matches.mapNotNull { match ->
            match.document.toObject(SpecialDto::class.java)?.toDomain()?.let { NearbyMatch(it, match.distanceMiles) }
        }
        NearbyQueryPage(matches, page.isFromCache)
    }

    override suspend fun getSimilarSpecials(
        specialId: String,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
    ): DomainResult<List<NearbyMatch<Special>>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val collection = firestoreLazy.get().collection(FirestorePaths.SPECIALS)
        val applyFilters: (Query) -> Query = { query -> query.whereEqualTo("status", SpecialStatus.PUBLISHED.value) }
        val page = GeoQueryExecutor.queryWithinRadius(collection, applyFilters, centerLatitude, centerLongitude, radiusMiles, limit + 1)
        val now = Instant.now()
        page.matches
            .asSequence()
            .filter { it.document.id != specialId }
            .mapNotNull { match -> match.document.toObject(SpecialDto::class.java)?.toDomain()?.let { NearbyMatch(it, match.distanceMiles) } }
            .filter { it.item.expiresAt.isAfter(now) }
            .take(limit)
            .toList()
    }

    override suspend fun getPublishedSpecialsForBusiness(businessId: String, limit: Int): DomainResult<List<Special>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().collection(FirestorePaths.SPECIALS)
                .whereEqualTo("businessId", businessId)
                .whereEqualTo("status", SpecialStatus.PUBLISHED.value)
                .orderBy("expiresAt")
                .limit(limit.toLong())
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toObject(SpecialDto::class.java)?.toDomain() }
        }
}
