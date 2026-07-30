import Foundation

/// Mirrors Android's `EventRepository`.
protocol EventRepository {
    func getEvent(eventId: String) async -> DomainResult<Event>

    /// Real-time single-document observation — used by the Event detail
    /// screen so a status change is reflected live, unlike `getEvent`'s
    /// one-shot fetch. `CachedValue.isFromCache` drives the "Showing saved
    /// information" offline label.
    func observeEvent(eventId: String) -> AsyncStream<DomainResult<CachedValue<Event>>>

    /// Up to `limit` other published, upcoming events in the same `category`
    /// within `radiusMiles` of `centerLatitude`/`centerLongitude`, nearest
    /// first, excluding `eventId` itself. Used by Event detail's "Similar
    /// Events" section.
    func getSimilarEvents(
        eventId: String,
        category: EventCategory,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int
    ) async -> DomainResult<[NearbyMatch<Event>]>

    /// Published events owned by `businessId`, soonest-starting first —
    /// Business detail's "Active Events" tab and Event detail's "View
    /// Business" content list both use this.
    func getPublishedEventsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Event]>

    func createEvent(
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
        startAt: Date,
        endAt: Date?,
        cost: Cost?,
        ticketUrl: String?,
        familyFriendly: Bool?,
        ageRestriction: String?,
        capacity: Int?
    ) async -> DomainResult<String>

    /// Auto-publishes a Gemini-discovered event straight to `status = 'published'`
    /// so it shows up in Home/Explore without a claim step. Requires `geo` —
    /// an event with no coordinates can't be placed in the geohash-indexed
    /// feed query.
    func createDiscoveredEvent(
        ownerUid: String,
        title: String,
        normalizedTitle: String,
        description: String?,
        category: EventCategory,
        organizerName: String?,
        venueName: String?,
        geo: GeoLocation,
        geohash: String,
        city: String?,
        state: String?,
        country: String?,
        startAt: Date,
        endAt: Date?,
        cost: Cost?,
        ticketUrl: String?,
        sourceUrl: String,
        sourceName: String,
        confidence: Double
    ) async -> DomainResult<String>

    func publishEvent(eventId: String) async -> DomainResult<Void>
    func cancelEvent(eventId: String) async -> DomainResult<Void>

    /// Published events within `radiusMiles` of the given center, nearest
    /// first, each paired with its exact distance. `category` is an optional
    /// server-side equality filter (Home's category chips); `limit` bounds
    /// the per-geohash-cell fetch. Never fetches an entire collection.
    func queryPublishedEventsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: EventCategory?,
        limit: Int
    ) async -> DomainResult<NearbyQueryPage<Event>>
}
