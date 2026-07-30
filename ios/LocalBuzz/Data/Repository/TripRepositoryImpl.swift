import FirebaseFirestore
import Foundation

/// Mirrors Android's `TripRepositoryImpl`.
final class TripRepositoryImpl: TripRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    /// Firestore's own hard cap on operations in a single `WriteBatch` — a
    /// trip with more items than this would need to be chunked into
    /// multiple batches (not needed yet; no trip UI allows anywhere near 500
    /// items).
    private static let maxBatchSize = 500

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func getTrip(tripId: String) async -> DomainResult<Trip> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.tripDoc(tripId)).getDocument()
            return try snapshot.data(as: TripDto.self).toDomain()
        }
    }

    func observeTrip(tripId: String) -> AsyncStream<DomainResult<CachedValue<Trip>>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in self.firestore().document(FirestorePaths.tripDoc(tripId)).snapshotStream() {
                            let trip = try snapshot.data(as: TripDto.self).toDomain()
                            continuation.yield(CachedValue(value: trip, isFromCache: snapshot.metadata.isFromCache))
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

    func observeUserTrips(uid: String) -> AsyncStream<DomainResult<CachedValue<[Trip]>>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        let query = self.firestore().collection(FirestorePaths.trips).whereField("ownerUid", isEqualTo: uid)
                        for try await snapshot in query.snapshotStream() {
                            let trips = snapshot.documents.compactMap { try? $0.data(as: TripDto.self).toDomain() }
                            continuation.yield(CachedValue(value: trips, isFromCache: snapshot.metadata.isFromCache))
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

    func createTrip(
        ownerUid: String,
        name: String,
        destinationLabel: String?,
        destinationGeo: GeoLocation?,
        destinationGeohash: String?,
        destinationCity: String?,
        destinationState: String?,
        destinationCountry: String?,
        timezone: String?,
        startDate: CalendarDate,
        endDate: CalendarDate,
        interests: [String],
        travelerType: String?,
        budget: String?,
        pace: TripPace,
        transportMode: TransportMode
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = tripCreateMap(
                ownerUid: ownerUid, name: name, destinationLabel: destinationLabel, destinationGeo: destinationGeo,
                destinationGeohash: destinationGeohash, destinationCity: destinationCity, destinationState: destinationState,
                destinationCountry: destinationCountry, timezone: timezone, startDate: startDate, endDate: endDate,
                interests: interests, travelerType: travelerType, budget: budget, pace: pace, transportMode: transportMode
            )
            let reference = self.firestore().collection(FirestorePaths.trips).document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func updateTrip(
        tripId: String,
        name: String,
        destinationLabel: String?,
        destinationGeo: GeoLocation?,
        destinationGeohash: String?,
        destinationCity: String?,
        destinationState: String?,
        destinationCountry: String?,
        timezone: String?,
        startDate: CalendarDate,
        endDate: CalendarDate,
        interests: [String],
        travelerType: String?,
        budget: String?,
        pace: TripPace,
        transportMode: TransportMode,
        status: TripStatus
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map = tripUpdateMap(
                name: name, destinationLabel: destinationLabel, destinationGeo: destinationGeo,
                destinationGeohash: destinationGeohash, destinationCity: destinationCity, destinationState: destinationState,
                destinationCountry: destinationCountry, timezone: timezone, startDate: startDate, endDate: endDate,
                interests: interests, travelerType: travelerType, budget: budget, pace: pace, transportMode: transportMode,
                status: status
            )
            try await self.firestore().document(FirestorePaths.tripDoc(tripId)).updateData(map as [String: Any])
        }
    }

    func deleteTrip(tripId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.tripDoc(tripId)).delete()
        }
    }

    func observeTripItems(tripId: String) -> AsyncStream<DomainResult<CachedValue<[TripItem]>>> {
        firestoreObserve(firebaseAvailability) {
            AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        let query = self.firestore()
                            .collection("\(FirestorePaths.trips)/\(tripId)/\(FirestorePaths.tripItemsSubcollection)")
                            .order(by: "sortOrder")
                        for try await snapshot in query.snapshotStream() {
                            let items = snapshot.documents.compactMap { try? $0.data(as: TripItemDto.self).toDomain(tripId: tripId) }
                            continuation.yield(CachedValue(value: items, isFromCache: snapshot.metadata.isFromCache))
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

    func getTripItems(tripId: String) async -> DomainResult<[TripItem]> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore()
                .collection("\(FirestorePaths.trips)/\(tripId)/\(FirestorePaths.tripItemsSubcollection)")
                .order(by: "sortOrder")
                .getDocuments()
            return snapshot.documents.compactMap { try? $0.data(as: TripItemDto.self).toDomain(tripId: tripId) }
        }
    }

    func getTripItem(tripId: String, itemId: String) async -> DomainResult<TripItem> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.tripItemDoc(tripId, itemId)).getDocument()
            return try snapshot.data(as: TripItemDto.self).toDomain(tripId: tripId)
        }
    }

    func createTripItem(
        tripId: String,
        type: TripItemType,
        eventId: String?,
        externalEventSnapshot: ExternalEventSnapshot?,
        title: String,
        date: CalendarDate?,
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
        isFixed: Bool
    ) async -> DomainResult<String> {
        await firestoreCall(firebaseAvailability) {
            let map = tripItemCreateMap(
                type: type, eventId: eventId, externalEventSnapshot: externalEventSnapshot, title: title, date: date,
                startTime: startTime, endTime: endTime, timezone: timezone, venueName: venueName, address: address, geo: geo,
                costLabel: costLabel, sourceType: sourceType, sourceUrl: sourceUrl, sourceName: sourceName, notes: notes,
                sortOrder: sortOrder, isFixed: isFixed
            )
            let reference = self.firestore()
                .collection("\(FirestorePaths.trips)/\(tripId)/\(FirestorePaths.tripItemsSubcollection)")
                .document()
            try await reference.setData(map as [String: Any])
            return reference.documentID
        }
    }

    func updateTripItem(
        tripId: String,
        itemId: String,
        title: String,
        date: CalendarDate?,
        startTime: String?,
        endTime: String?,
        timezone: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        costLabel: String?,
        notes: String?,
        isFixed: Bool
    ) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            let map = tripItemUpdateMap(
                title: title, date: date, startTime: startTime, endTime: endTime, timezone: timezone, venueName: venueName,
                address: address, geo: geo, costLabel: costLabel, notes: notes, isFixed: isFixed
            )
            try await self.firestore().document(FirestorePaths.tripItemDoc(tripId, itemId)).updateData(map as [String: Any])
        }
    }

    func deleteTripItem(tripId: String, itemId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.tripItemDoc(tripId, itemId)).delete()
        }
    }

    private enum BatchSizeError: Error { case tooManyItems }

    func batchUpdateSortOrders(tripId: String, sortOrders: [(itemId: String, sortOrder: Int)]) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            if sortOrders.isEmpty { return }
            guard sortOrders.count <= Self.maxBatchSize else { throw BatchSizeError.tooManyItems }
            let db = self.firestore()
            let batch = db.batch()
            for (itemId, sortOrder) in sortOrders {
                batch.updateData(["sortOrder": sortOrder], forDocument: db.document(FirestorePaths.tripItemDoc(tripId, itemId)))
            }
            try await batch.commit()
        }
    }
}
