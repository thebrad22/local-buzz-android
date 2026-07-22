package com.localbuzz.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.datasource.firestore.GeoQueryExecutor
import com.localbuzz.app.data.datasource.firestore.firestoreCall
import com.localbuzz.app.data.dto.EventDto
import com.localbuzz.app.data.mapper.eventCancelMap
import com.localbuzz.app.data.mapper.eventCreateMap
import com.localbuzz.app.data.mapper.eventPublishMap
import com.localbuzz.app.data.mapper.toDomain
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.repository.EventRepository
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import java.time.Instant
import javax.inject.Inject

class EventRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val dispatcherProvider: DispatcherProvider,
) : EventRepository {

    override suspend fun getEvent(eventId: String): DomainResult<Event> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            val snapshot = firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).get().await()
            snapshot.toObject(EventDto::class.java)!!.toDomain()
        }

    override suspend fun createEvent(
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
    ): DomainResult<String> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val map = eventCreateMap(
            ownerUid, businessId, organizerName, title, normalizedTitle, description, category, imageUrl,
            venueName, address, geo, geohash, city, state, country, timezone, startAt, endAt, cost,
            ticketUrl, familyFriendly, ageRestriction, capacity,
        )
        val reference = firestoreLazy.get().collection(FirestorePaths.EVENTS).document()
        reference.set(map).await()
        reference.id
    }

    override suspend fun publishEvent(eventId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).update(eventPublishMap()).await()
        }

    override suspend fun cancelEvent(eventId: String): DomainResult<Unit> =
        firestoreCall(firebaseAvailability, dispatcherProvider) {
            firestoreLazy.get().document(FirestorePaths.eventDoc(eventId)).update(eventCancelMap()).await()
        }

    override suspend fun queryPublishedEventsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
    ): DomainResult<List<Event>> = firestoreCall(firebaseAvailability, dispatcherProvider) {
        val collection = firestoreLazy.get().collection(FirestorePaths.EVENTS)
        val applyFilters: (Query) -> Query = { query -> query.whereEqualTo("status", EventStatus.PUBLISHED.value) }
        val documents = GeoQueryExecutor.queryWithinRadius(collection, applyFilters, centerLatitude, centerLongitude, radiusMiles)
        documents.mapNotNull { it.toObject(EventDto::class.java)?.toDomain() }
    }
}
