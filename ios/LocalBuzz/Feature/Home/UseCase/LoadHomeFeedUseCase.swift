import Foundation

/// One nearby-query result per collection, each independently
/// success/failure — so one query failing never blanks the other two
/// sections (`APP_SPEC.md`: "avoid one section failure blanking the entire
/// Home screen"). Mirrors Android's `feature.home.usecase.HomeFeedBundle`.
struct HomeFeedBundle {
    let events: DomainResult<NearbyQueryPage<Event>>
    let specials: DomainResult<NearbyQueryPage<Special>>
    let businesses: DomainResult<NearbyQueryPage<Business>>
}

/// The "LoadHomeFeed"/"RefreshHomeFeed" use case (`APP_SPEC.md`) — one
/// concurrent, one-shot, bounded fetch per collection (never a real-time
/// listener on any of the three; see `HOME_FEED.md`'s performance section).
/// The same call serves both the initial load and pull-to-refresh; the view
/// model decides how to present `isInitialLoading` vs. `isRefreshing`.
/// Mirrors Android's `feature.home.usecase.LoadHomeFeedUseCase`.
struct LoadHomeFeedUseCase {
    let eventRepository: EventRepository
    let specialRepository: SpecialRepository
    let businessRepository: BusinessRepository

    func callAsFunction(center: GeoLocation, radiusMiles: Double, categoryChip: HomeCategoryChip, limit: Int) async -> HomeFeedBundle {
        async let events = eventRepository.queryPublishedEventsNear(
            centerLatitude: center.latitude,
            centerLongitude: center.longitude,
            radiusMiles: radiusMiles,
            category: categoryChip.eventCategory,
            limit: limit
        )
        async let specials = specialRepository.queryPublishedSpecialsNear(
            centerLatitude: center.latitude,
            centerLongitude: center.longitude,
            radiusMiles: radiusMiles,
            limit: limit
        )
        async let businesses = businessRepository.queryActiveBusinessesNear(
            centerLatitude: center.latitude,
            centerLongitude: center.longitude,
            radiusMiles: radiusMiles,
            category: categoryChip.businessCategoryFilter,
            limit: limit
        )
        return await HomeFeedBundle(events: events, specials: specials, businesses: businesses)
    }
}
