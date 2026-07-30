import Foundation

/// Mirrors Android's `BusinessRepository`.
protocol BusinessRepository {
    func getBusiness(businessId: String) async -> DomainResult<Business>

    /// Real-time observation for the Business detail screen.
    func observeBusiness(businessId: String) -> AsyncStream<DomainResult<CachedValue<Business>>>

    /// Published, not-yet-ended events owned by this business, soonest
    /// first — thin wrapper over `EventRepository.getPublishedEventsForBusiness`
    /// plus an in-memory "hasn't ended" filter.
    func getActiveEventsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Event]>

    /// Published, not-yet-expired specials owned by this business, soonest-
    /// expiring first.
    func getActiveSpecialsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Special]>

    func createBusiness(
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
        timezone: String?
    ) async -> DomainResult<String>

    /// Auto-publishes a Gemini-discovered business straight to `status = 'active'`
    /// so it shows up in Home/Explore without a claim step. Requires `geo` —
    /// a business with no coordinates can't be placed in the geohash-indexed
    /// feed query.
    func createDiscoveredBusiness(
        ownerUid: String,
        name: String,
        normalizedName: String,
        slug: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        geo: GeoLocation,
        geohash: String,
        city: String?,
        state: String?,
        country: String?,
        sourceUrl: String,
        sourceName: String,
        confidence: Double,
        hours: BusinessHours?
    ) async -> DomainResult<String>

    func updateBusinessProfile(
        businessId: String,
        name: String?,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: SocialLinks?,
        address: Address?,
        logoUrl: String?,
        coverImageUrl: String?
    ) async -> DomainResult<Void>

    /// Active businesses within `radiusMiles` of the given center, nearest
    /// first, each paired with its exact distance. `category` is an optional
    /// server-side equality filter on the business's free-form `category`
    /// string.
    func queryActiveBusinessesNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: String?,
        limit: Int
    ) async -> DomainResult<NearbyQueryPage<Business>>

    func submitVerificationRequest(
        businessId: String,
        requesterUid: String,
        method: BusinessVerificationRequestMethod,
        businessEmail: String?,
        businessPhone: String?,
        evidenceStoragePath: String?,
        notes: String?
    ) async -> DomainResult<String>
}
