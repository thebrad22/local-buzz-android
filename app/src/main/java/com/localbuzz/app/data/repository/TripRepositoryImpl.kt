package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.datasource.firestore.firestoreObserve
import com.localbuzz.app.data.datasource.firestore.snapshotFlow
import com.localbuzz.app.data.dto.TripDto
import com.localbuzz.app.data.dto.TripItemDto
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.data.mapper.tripCreateMap
import com.localbuzz.app.data.mapper.tripItemCreateMap
import com.localbuzz.app.data.mapper.tripItemUpdateMap
import com.localbuzz.app.data.mapper.tripUpdateMap
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.ExternalEventSnapshot
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import com.localbuzz.app.domain.model.TripPace
import com.localbuzz.app.domain.model.TripStatus
import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.repository.TripRepository
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import javax.inject.Inject

class TripRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : TripRepository {

    override suspend fun getTrip(tripId: String): DomainResult<Trip> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.tripDoc(tripId)).get().await()
            snapshot.toObject(TripDto::class.java)?.toDomain() ?: throw NoSuchElementException("Trip $tripId not found")
        }

    override fun observeTrip(tripId: String): Flow<DomainResult<CachedValue<Trip>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().document(FirestorePaths.tripDoc(tripId))
                .snapshotFlow()
                .map { snapshot ->
                    val trip = snapshot.toObject(TripDto::class.java)?.toDomain()
                        ?: throw NoSuchElementException("Trip $tripId not found")
                    CachedValue(trip, snapshot.metadata.isFromCache)
                }
        }

    override fun observeUserTrips(uid: String): Flow<DomainResult<CachedValue<List<Trip>>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get().collection(FirestorePaths.TRIPS)
                .whereEqualTo("ownerUid", uid)
                .snapshotFlow()
                .map { snapshot ->
                    CachedValue(
                        snapshot.documents.mapNotNull { it.toObject(TripDto::class.java)?.toDomain() },
                        snapshot.metadata.isFromCache,
                    )
                }
        }

    override suspend fun createTrip(
        ownerUid: String,
        name: String,
        destinationLabel: String?,
        destinationGeo: GeoLocation?,
        destinationGeohash: String?,
        destinationCity: String?,
        destinationState: String?,
        destinationCountry: String?,
        timezone: String?,
        startDate: LocalDate,
        endDate: LocalDate,
        interests: List<String>,
        travelerType: String?,
        budget: String?,
        pace: TripPace,
        transportMode: TransportMode,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = tripCreateMap(
            ownerUid, name, destinationLabel, destinationGeo, destinationGeohash, destinationCity,
            destinationState, destinationCountry, timezone, startDate, endDate, interests,
            travelerType, budget, pace, transportMode,
        )
        val reference = firestoreLazy.get().collection(FirestorePaths.TRIPS).document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun updateTrip(
        tripId: String,
        name: String,
        destinationLabel: String?,
        destinationGeo: GeoLocation?,
        destinationGeohash: String?,
        destinationCity: String?,
        destinationState: String?,
        destinationCountry: String?,
        timezone: String?,
        startDate: LocalDate,
        endDate: LocalDate,
        interests: List<String>,
        travelerType: String?,
        budget: String?,
        pace: TripPace,
        transportMode: TransportMode,
        status: TripStatus,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = tripUpdateMap(
            name, destinationLabel, destinationGeo, destinationGeohash, destinationCity,
            destinationState, destinationCountry, timezone, startDate, endDate, interests,
            travelerType, budget, pace, transportMode, status,
        )
        firestoreLazy.get().document(FirestorePaths.tripDoc(tripId)).update(map).await()
        Unit
    }

    override suspend fun deleteTrip(tripId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.tripDoc(tripId)).delete().await()
            Unit
        }

    override fun observeTripItems(tripId: String): Flow<DomainResult<CachedValue<List<TripItem>>>> =
        firestoreObserve(firebaseAvailability) {
            firestoreLazy.get()
                .collection("${FirestorePaths.TRIPS}/$tripId/${FirestorePaths.TRIP_ITEMS_SUBCOLLECTION}")
                .orderBy("sortOrder")
                .snapshotFlow()
                .map { snapshot ->
                    CachedValue(
                        snapshot.documents.mapNotNull { it.toObject(TripItemDto::class.java)?.toDomain(tripId) },
                        snapshot.metadata.isFromCache,
                    )
                }
        }

    override suspend fun getTripItems(tripId: String): DomainResult<List<TripItem>> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get()
                .collection("${FirestorePaths.TRIPS}/$tripId/${FirestorePaths.TRIP_ITEMS_SUBCOLLECTION}")
                .orderBy("sortOrder")
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toObject(TripItemDto::class.java)?.toDomain(tripId) }
        }

    override suspend fun getTripItem(tripId: String, itemId: String): DomainResult<TripItem> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.tripItemDoc(tripId, itemId)).get().await()
            snapshot.toObject(TripItemDto::class.java)?.toDomain(tripId) ?: throw NoSuchElementException("Trip item $itemId not found")
        }

    override suspend fun createTripItem(
        tripId: String,
        type: TripItemType,
        eventId: String?,
        externalEventSnapshot: ExternalEventSnapshot?,
        title: String,
        date: LocalDate?,
        startTime: String?,
        endTime: String?,
        timezone: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        costLabel: String?,
        sourceType: SourceType,
        sourceUrl: String?,
        sourceName: String?,
        notes: String?,
        sortOrder: Int,
        isFixed: Boolean,
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = tripItemCreateMap(
            type, eventId, externalEventSnapshot, title, date, startTime, endTime, timezone,
            venueName, address, geo, costLabel, sourceType, sourceUrl, sourceName, notes, sortOrder, isFixed,
        )
        val reference = firestoreLazy.get()
            .collection("${FirestorePaths.TRIPS}/$tripId/${FirestorePaths.TRIP_ITEMS_SUBCOLLECTION}")
            .document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun updateTripItem(
        tripId: String,
        itemId: String,
        title: String,
        date: LocalDate?,
        startTime: String?,
        endTime: String?,
        timezone: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        costLabel: String?,
        notes: String?,
        isFixed: Boolean,
    ): DomainResult<Unit> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = tripItemUpdateMap(title, date, startTime, endTime, timezone, venueName, address, geo, costLabel, notes, isFixed)
        firestoreLazy.get().document(FirestorePaths.tripItemDoc(tripId, itemId)).update(map).await()
        Unit
    }

    override suspend fun deleteTripItem(tripId: String, itemId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.tripItemDoc(tripId, itemId)).delete().await()
            Unit
        }

    override suspend fun batchUpdateSortOrders(tripId: String, sortOrders: List<Pair<String, Int>>): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            if (sortOrders.isEmpty()) return@firestoreCall Unit
            if (sortOrders.size > MAX_BATCH_SIZE) {
                throw IllegalArgumentException("Cannot batch-update more than $MAX_BATCH_SIZE items at once")
            }
            val db = firestoreLazy.get()
            val batch = db.batch()
            sortOrders.forEach { (itemId, sortOrder) ->
                batch.update(db.document(FirestorePaths.tripItemDoc(tripId, itemId)), mapOf("sortOrder" to sortOrder))
            }
            batch.commit().await()
            Unit
        }

    private companion object {
        // Firestore's own hard cap on operations in a single WriteBatch — a trip with more
        // items than this would need to be chunked into multiple batches (not needed yet;
        // no trip UI in this chunk allows anywhere near 500 items).
        const val MAX_BATCH_SIZE = 500
    }
}
