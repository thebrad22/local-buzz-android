import Foundation

/// Mirrors Android's `TripRepository` interface.
protocol TripRepository {
    func getTrip(tripId: String) async -> DomainResult<Trip>

    /// Real-time single-trip observation (`CachedValue.isFromCache` drives
    /// Trip detail's offline label) — Trips Core.
    func observeTrip(tripId: String) -> AsyncStream<DomainResult<CachedValue<Trip>>>

    func observeUserTrips(uid: String) -> AsyncStream<DomainResult<CachedValue<[Trip]>>>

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
    ) async -> DomainResult<String>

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
    ) async -> DomainResult<Void>

    func deleteTrip(tripId: String) async -> DomainResult<Void>

    func observeTripItems(tripId: String) -> AsyncStream<DomainResult<CachedValue<[TripItem]>>>

    /// One-shot fetch — used by the Trips list screen's per-trip summary
    /// (item count, next activity, conflict indicator), where a live
    /// listener per trip card would be unnecessary overhead.
    func getTripItems(tripId: String) async -> DomainResult<[TripItem]>

    func getTripItem(tripId: String, itemId: String) async -> DomainResult<TripItem>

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
    ) async -> DomainResult<String>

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
    ) async -> DomainResult<Void>

    func deleteTripItem(tripId: String, itemId: String) async -> DomainResult<Void>

    /// Single batched write for every `(itemId, sortOrder)` pair — used by
    /// manual reorder and by applying/undoing a Basic Optimization proposal,
    /// so a multi-item reorder is never one Firestore write per item change.
    func batchUpdateSortOrders(tripId: String, sortOrders: [(itemId: String, sortOrder: Int)]) async -> DomainResult<Void>
}
