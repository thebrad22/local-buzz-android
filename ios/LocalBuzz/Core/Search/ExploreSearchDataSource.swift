import Foundation

/// The swappable search backend behind `ExploreRepository`. Firestore is not
/// a true full-text search engine, so the shape of this protocol is
/// deliberately backend-agnostic: it only asks for a geo-bounded page per
/// collection, never a Firestore-specific query object. Today's only
/// implementation (`FirestoreExploreSearchDataSource`) composes the existing
/// geohash-bounded `EventRepository`/`SpecialRepository`/`BusinessRepository`
/// queries. Mirrors Android's `core.search.ExploreSearchDataSource`.
protocol ExploreSearchDataSource {
    func searchEvents(center: GeoLocation, radiusMiles: Double, category: EventCategory?, limit: Int) async -> DomainResult<NearbyQueryPage<Event>>
    func searchSpecials(center: GeoLocation, radiusMiles: Double, limit: Int) async -> DomainResult<NearbyQueryPage<Special>>
    func searchBusinesses(center: GeoLocation, radiusMiles: Double, category: String?, limit: Int) async -> DomainResult<NearbyQueryPage<Business>>
}

/// Composes the existing geohash-bounded, status-filtered nearby-query
/// methods rather than re-implementing `GeoQueryExecutor` calls a second
/// time. Mirrors Android's `data.datasource.explore.FirestoreExploreSearchDataSource`.
struct FirestoreExploreSearchDataSource: ExploreSearchDataSource {
    let eventRepository: EventRepository
    let specialRepository: SpecialRepository
    let businessRepository: BusinessRepository

    func searchEvents(center: GeoLocation, radiusMiles: Double, category: EventCategory?, limit: Int) async -> DomainResult<NearbyQueryPage<Event>> {
        await eventRepository.queryPublishedEventsNear(
            centerLatitude: center.latitude, centerLongitude: center.longitude,
            radiusMiles: radiusMiles, category: category, limit: limit
        )
    }

    func searchSpecials(center: GeoLocation, radiusMiles: Double, limit: Int) async -> DomainResult<NearbyQueryPage<Special>> {
        await specialRepository.queryPublishedSpecialsNear(
            centerLatitude: center.latitude, centerLongitude: center.longitude, radiusMiles: radiusMiles, limit: limit
        )
    }

    func searchBusinesses(center: GeoLocation, radiusMiles: Double, category: String?, limit: Int) async -> DomainResult<NearbyQueryPage<Business>> {
        await businessRepository.queryActiveBusinessesNear(
            centerLatitude: center.latitude, centerLongitude: center.longitude,
            radiusMiles: radiusMiles, category: category, limit: limit
        )
    }
}
