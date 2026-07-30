import Foundation

/// The single repository the business-management feature depends on.
/// Composes the existing read/create-capable `BusinessRepository`/
/// `EventRepository`/`SpecialRepository` (delegating to them wherever they
/// already cover an operation) with new data sources for everything they
/// don't: "my businesses" listing, business hours/location/status writes,
/// event/special edit-after-create/unpublish/duplicate/soft-delete, media
/// uploads, and analytics reads. See `BUSINESS_MANAGEMENT.md` for the full
/// design writeup, including why event/special *creation* is duplicated here
/// (client-generated deterministic IDs for idempotency) rather than calling
/// through to `EventRepository.createEvent`/`SpecialRepository.createSpecial`.
/// Mirrors Android's `BusinessManagementRepository`.
protocol BusinessManagementRepository {

    // MARK: My Businesses

    func getMyBusinesses(uid: String) async -> DomainResult<[Business]>

    /// Every event owned by `businessId` whose status is in `statuses` — powers the dashboard's Draft/Published/Expired tabs, which need `draft`-status content that `EventRepository.getPublishedEventsForBusiness` (published-only) never returns.
    /// `statuses` is an array rather than Android's `Set<EventStatus>` — order
    /// is irrelevant to the underlying `whereField(in:)` query, and this avoids
    /// adding `Hashable` conformance to Chunk 5's already-shipped `EventStatus`
    /// enum for a single call site.
    func getEventsForBusiness(businessId: String, statuses: [EventStatus], limit: Int) async -> DomainResult<[Event]>

    func getSpecialsForBusiness(businessId: String, statuses: [SpecialStatus], limit: Int) async -> DomainResult<[Special]>

    // MARK: Business registration / editing

    /// Registers a new business (delegates to `BusinessRepository.createBusiness`).
    func registerBusiness(
        ownerUid: String, name: String, category: String, description: String?, email: String?, phone: String?,
        websiteUrl: String?, socialLinks: SocialLinks, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<String>

    /// Profile fields already covered by `BusinessRepository.updateBusinessProfile`.
    func updateBusinessProfile(
        businessId: String, name: String?, description: String?, email: String?, phone: String?, websiteUrl: String?,
        socialLinks: SocialLinks?, address: Address?, logoUrl: String?, coverImageUrl: String?
    ) async -> DomainResult<Void>

    /// Category/location fields `updateBusinessProfile` doesn't cover.
    func updateBusinessLocation(
        businessId: String, category: String?, address: Address?, geo: GeoLocation?, geohash: String?,
        city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<Void>

    func updateBusinessHours(businessId: String, hours: BusinessHours) async -> DomainResult<Void>

    func updateProfileCompleteness(businessId: String, score: Int) async -> DomainResult<Void>

    /// Clears `logoUrl`/`coverImageUrl` to `nil` — `BusinessRepository.updateBusinessProfile`'s
    /// write map only ever *sets* a new value, so it cannot express "remove the image".
    func removeLogo(businessId: String) async -> DomainResult<Void>
    func removeCover(businessId: String) async -> DomainResult<Void>

    /// Blocked by `firestore.rules` today — see `BUSINESS_MANAGEMENT.md` §5.
    func setBusinessStatus(businessId: String, status: BusinessStatus) async -> DomainResult<Void>

    // MARK: Verification

    func submitVerificationRequest(
        businessId: String, requesterUid: String, method: BusinessVerificationRequestMethod,
        businessEmail: String?, businessPhone: String?, evidenceStoragePath: String?, notes: String?
    ) async -> DomainResult<String>

    // MARK: Media

    func uploadLogo(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadCover(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadEventImage(businessId: String, eventId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadSpecialImage(businessId: String, specialId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadVerificationDocument(businessId: String, requestId: String, localURL: URL, mimeType: String, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func deleteUploadedAsset(downloadURL: String) async -> DomainResult<Void>

    // MARK: Events

    /// `eventId` is a client-generated deterministic ID (see type doc) — reused verbatim on retry so a repeated call after a network interruption never creates a duplicate document.
    func createEventDraft(
        eventId: String, ownerUid: String, businessId: String?, organizerName: String?, title: String,
        normalizedTitle: String, description: String?, category: EventCategory, imageUrl: String?, venueName: String?,
        address: Address?, geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?,
        timezone: String?, startAt: Date, endAt: Date?, cost: Cost?, ticketUrl: String?, familyFriendly: Bool?,
        ageRestriction: String?, capacity: Int?
    ) async -> DomainResult<Void>

    func updateEvent(
        eventId: String, organizerName: String?, title: String?, normalizedTitle: String?, description: String?,
        category: EventCategory?, imageUrl: String?, venueName: String?, address: Address?, geo: GeoLocation?,
        geohash: String?, city: String?, state: String?, country: String?, timezone: String?, startAt: Date?,
        endAt: Date?, cost: Cost?, ticketUrl: String?, familyFriendly: Bool?, ageRestriction: String?, capacity: Int?
    ) async -> DomainResult<Void>

    func publishEvent(eventId: String) async -> DomainResult<Void>
    func unpublishEvent(eventId: String) async -> DomainResult<Void>
    func softDeleteEvent(eventId: String) async -> DomainResult<Void>

    /// Creates a new draft event (`newEventId`, client-generated) pre-filled from `source`. `ownerUid` is passed explicitly rather than read from `source` since `Event.ownerUid` is nullable on the domain model (externally-sourced events); duplication is only ever offered for the caller's own business content, so the caller always has a real, non-nil uid on hand.
    func duplicateEvent(newEventId: String, ownerUid: String, source: Event) async -> DomainResult<Void>

    // MARK: Specials

    func createSpecialDraft(
        specialId: String, ownerUid: String, businessId: String, title: String, normalizedTitle: String,
        description: String?, imageUrl: String?, originalPrice: Double?, offerPrice: Double?, currency: String?,
        couponCode: String?, terms: String?, startsAt: Date, expiresAt: Date, redemptionUrl: String?,
        redemptionInstructions: String?, inStore: Bool, online: Bool, quantityCap: Int?, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?
    ) async -> DomainResult<Void>

    func updateSpecial(
        specialId: String, title: String?, normalizedTitle: String?, description: String?, imageUrl: String?,
        originalPrice: Double?, offerPrice: Double?, currency: String?, couponCode: String?, terms: String?,
        startsAt: Date?, expiresAt: Date?, redemptionUrl: String?, redemptionInstructions: String?, inStore: Bool?,
        online: Bool?, quantityCap: Int?, address: Address?, geo: GeoLocation?, geohash: String?, city: String?,
        state: String?, country: String?, timezone: String?
    ) async -> DomainResult<Void>

    func publishSpecial(specialId: String) async -> DomainResult<Void>
    func unpublishSpecial(specialId: String) async -> DomainResult<Void>
    func softDeleteSpecial(specialId: String) async -> DomainResult<Void>
    func duplicateSpecial(newSpecialId: String, source: Special) async -> DomainResult<Void>

    // MARK: Analytics

    func getContentAnalytics(entityType: String, entityId: String, now: Date) async -> DomainResult<BusinessContentAnalyticsSummary>
}

/// Default-argument convenience overloads (Swift protocols can't declare
/// default parameter values on the requirement itself), matching Android's
/// `onProgress: (Float) -> Unit = {}` / trailing-optional-parameter call sites.
extension BusinessManagementRepository {
    func uploadLogo(businessId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadLogo(businessId: businessId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadCover(businessId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadCover(businessId: businessId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadEventImage(businessId: String, eventId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadEventImage(businessId: businessId, eventId: eventId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadSpecialImage(businessId: String, specialId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadSpecialImage(businessId: businessId, specialId: specialId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadVerificationDocument(businessId: String, requestId: String, localURL: URL, mimeType: String) async -> DomainResult<String> {
        await uploadVerificationDocument(businessId: businessId, requestId: requestId, localURL: localURL, mimeType: mimeType, onProgress: { _ in })
    }
}
