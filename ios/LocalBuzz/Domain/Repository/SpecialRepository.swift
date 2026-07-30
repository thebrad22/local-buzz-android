import Foundation

/// Mirrors Android's `SpecialRepository`.
protocol SpecialRepository {
    func getSpecial(specialId: String) async -> DomainResult<Special>

    /// Real-time observation for the Special detail screen (a coupon
    /// getting removed/expired while the screen is open should update live).
    func observeSpecial(specialId: String) -> AsyncStream<DomainResult<CachedValue<Special>>>

    /// Up to `limit` other published, currently-active specials within
    /// `radiusMiles`, nearest first, excluding `specialId`. Specials have no
    /// category field, so "similar" here means area + active window only,
    /// not a category match.
    func getSimilarSpecials(
        specialId: String,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int
    ) async -> DomainResult<[NearbyMatch<Special>]>

    /// Published specials owned by `businessId`, soonest-expiring first.
    func getPublishedSpecialsForBusiness(businessId: String, limit: Int) async -> DomainResult<[Special]>

    func createSpecial(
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
        startsAt: Date,
        expiresAt: Date,
        redemptionUrl: String?,
        redemptionInstructions: String?,
        inStore: Bool,
        online: Bool,
        quantityCap: Int?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?
    ) async -> DomainResult<String>

    func publishSpecial(specialId: String) async -> DomainResult<Void>

    /// Published, currently-active specials (`expiresAt > now` is applied by
    /// the caller, since Firestore can't combine a second range filter with
    /// the geohash range) within `radiusMiles` of the given center, nearest
    /// first, each paired with its exact distance.
    func queryPublishedSpecialsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int
    ) async -> DomainResult<NearbyQueryPage<Special>>
}
