import FirebaseFirestore
import Foundation

/// Mirrors Android's `EventRepositoryImpl`.
final class EventRepositoryImpl: EventRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getEvent(eventId: String) async -> DomainResult<Event> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.eventDoc(eventId)).getDocument()
            return try snapshot.data(as: EventDto.self).toDomain()
        }
    }

    func observeEvent(eventId: String) -> AsyncStream<DomainResult<CachedValue<Event>>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.eventDoc(eventId)).snapshotStream() {
                            let event = try snapshot.data(as: EventDto.self).toDomain()
                            continuation.yield(CachedValue(value: event, isFromCache: snapshot.metadata.isFromCache))
                        }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in task.cancel() }
            }
        }
    }

    func createEvent(
        ownerUid: String, businessId: String?, organizerName: String?, title: String, normalizedTitle: String,
        description: String?, category: EventCategory, imageUrl: String?, venueName: String?, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?,
        startAt: Date, endAt: Date?, cost: Cost?, ticketUrl: String?, familyFriendly: Bool?, ageRestriction: String?,
        capacity: Int?
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = eventCreateMap(
                ownerUid: ownerUid, businessId: businessId, organizerName: organizerName, title: title,
                normalizedTitle: normalizedTitle, description: description, category: category, imageUrl: imageUrl,
                venueName: venueName, address: address, geo: geo, geohash: geohash, city: city, state: state,
                country: country, timezone: timezone, startAt: startAt, endAt: endAt, cost: cost, ticketUrl: ticketUrl,
                familyFriendly: familyFriendly, ageRestriction: ageRestriction, capacity: capacity
            )
            let reference = self.firestore().collection(FirestorePaths.events).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func createDiscoveredEvent(
        ownerUid: String, title: String, normalizedTitle: String, description: String?, category: EventCategory,
        organizerName: String?, venueName: String?, geo: GeoLocation, geohash: String, city: String?, state: String?,
        country: String?, startAt: Date, endAt: Date?, cost: Cost?, ticketUrl: String?, sourceUrl: String,
        sourceName: String, confidence: Double
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = eventDiscoveryCreateMap(
                ownerUid: ownerUid, title: title, normalizedTitle: normalizedTitle, description: description,
                category: category, organizerName: organizerName, venueName: venueName, geo: geo, geohash: geohash,
                city: city, state: state, country: country, startAt: startAt, endAt: endAt, cost: cost,
                ticketUrl: ticketUrl, sourceUrl: sourceUrl, sourceName: sourceName, confidence: confidence
            )
            let reference = self.firestore().collection(FirestorePaths.events).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func publishEvent(eventId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).updateData(eventPublishMap())
        }
    }

    func cancelEvent(eventId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.eventDoc(eventId)).updateData(eventCancelMap())
        }
    }

    func queryPublishedEventsNear(
        centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: EventCategory?, limit: Int
    ) async -> DomainResult<NearbyQueryPage<Event>> {
        await firestoreCall(firebaseAvailability) {
            let collection = self.firestore().collection(FirestorePaths.events)
            let applyFilters: (Query) -> Query = { query in
                let statusFiltered = query.whereField("status", isEqualTo: EventStatus.published.rawValue)
                return category.map { statusFiltered.whereField("category", isEqualTo: $0.rawValue) } ?? statusFiltered
            }
            let page = try await GeoQueryExecutor.queryWithinRadius(
                collection: collection, applyFilters: applyFilters, centerLatitude: centerLatitude,
                centerLongitude: centerLongitude, radiusMiles: radiusMiles, limit: limit
            )
            let matches = page.matches.compactMap { match -> NearbyMatch<Event>? in
                guard let event = try? match.document.data(as: EventDto.self).toDomain() else { return nil }
                return NearbyMatch(item: event, distanceMiles: match.distanceMiles)
            }
            return NearbyQueryPage(matches: matches, isFromCache: page.isFromCache)
        }
    }

    func getSimilarEvents(
        eventId: String, category: EventCategory, centerLatitude: Double, centerLongitude: Double,
        radiusMiles: Double, limit: Int
    ) async -> DomainResult<[NearbyMatch<Event>]> {
        await firestoreCall(firebaseAvailability) {
            let collection = self.firestore().collection(FirestorePaths.events)
            let applyFilters: (Query) -> Query = { query in
                query.whereField("status", isEqualTo: EventStatus.published.rawValue)
                    .whereField("category", isEqualTo: category.rawValue)
            }
            // Over-fetch by the excluded item so dropping the current event still leaves up to `limit` results.
            let page = try await GeoQueryExecutor.queryWithinRadius(
                collection: collection, applyFilters: applyFilters, centerLatitude: centerLatitude,
                centerLongitude: centerLongitude, radiusMiles: radiusMiles, limit: limit + 1
            )
            let now = Date()
            return page.matches
                .filter { $0.document.documentID != eventId }
                .compactMap { match -> NearbyMatch<Event>? in
                    guard let event = try? match.document.data(as: EventDto.self).toDomain() else { return nil }
                    return NearbyMatch(item: event, distanceMiles: match.distanceMiles)
                }
                .filter { $0.item.startAt > now }
                .prefix(limit)
                .map { $0 }
        }
    }

    func getPublishedEventsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Event]> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().collection(FirestorePaths.events)
                .whereField("businessId", isEqualTo: businessId)
                .whereField("status", isEqualTo: EventStatus.published.rawValue)
                .order(by: "startAt")
                .limit(to: limit)
                .getDocuments()
            return snapshot.documents.compactMap { try? $0.data(as: EventDto.self).toDomain() }
        }
    }
}
