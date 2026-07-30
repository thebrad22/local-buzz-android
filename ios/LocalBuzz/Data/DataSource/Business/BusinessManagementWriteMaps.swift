import FirebaseFirestore
import Foundation

/// Write-map builders for the management operations `BusinessRepository`/
/// `EventRepository`/`SpecialRepository` don't cover (business location/
/// status updates, event/special edit-after-create/unpublish/soft-delete).
/// Same hand-built-`[String: Any?]`-never-a-DTO convention as
/// `BusinessMapper.swift`/`EventMapper.swift`/`SpecialMapper.swift` so
/// server-forced fields can never be smuggled in from caller input. Mirrors
/// Android's `BusinessManagementWriteMaps.kt`.
///
/// `BusinessHours.toWriteMap()` already exists on `BusinessMapper.swift` (it
/// was needed there for `businessDiscoveryCreateMap`), so `businessHoursUpdateMap`
/// below reuses it rather than duplicating a second write-map encoder.
/// Event/special *creation* deliberately reuses the existing
/// `eventCreateMap()`/`specialCreateMap()` from `Data/Mapper` unchanged (see
/// `BusinessManagementRepositoryImpl`) — only the document ID strategy
/// differs (client-generated, for idempotency), not the payload shape.

/// `hours` is not settable via `BusinessRepository.updateBusinessProfile` today — this is the only write path for it.
func businessHoursUpdateMap(hours: BusinessHours) -> [String: Any] {
    ["hours": hours.toWriteMap(), "updatedAt": FieldValue.serverTimestamp()]
}

/// Category + location fields, also not covered by `updateBusinessProfile`.
func businessLocationUpdateMap(
    category: String?,
    address: Address?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    timezone: String?
) -> [String: Any] {
    var map: [String: Any] = ["updatedAt": FieldValue.serverTimestamp()]
    if let category { map["category"] = category }
    if let address { map["address"] = address.toWriteMap() }
    if let geo { map["geo"] = geo.toGeoPoint() }
    if let geohash { map["geohash"] = geohash }
    if let city { map["city"] = city }
    if let state { map["state"] = state }
    if let country { map["country"] = country }
    if let timezone { map["timezone"] = timezone }
    return map
}

func businessProfileCompletenessMap(score: Int) -> [String: Any] {
    ["profileCompleteness": score, "updatedAt": FieldValue.serverTimestamp()]
}

/// Business `status` transitions (draft->active "publish", active->inactive
/// "deactivate"). `firestore.rules` does **not** currently include `status`
/// in the owner/manager update allowlist for `businesses/{businessId}` — this
/// write will fail with `permissionDenied` until that rules change lands
/// (see `BUSINESS_MANAGEMENT.md` §5/`INTEGRATION_REQUIREMENTS.md`).
/// Code-complete now so it works the moment the rule is updated.
func businessStatusTransitionMap(status: BusinessStatus) -> [String: Any] {
    var map: [String: Any] = ["status": status.rawValue, "updatedAt": FieldValue.serverTimestamp()]
    if status == .active { map["publishedAt"] = FieldValue.serverTimestamp() }
    return map
}

// MARK: - Events

/// Partial edit-after-create update — every field in `firestore.rules`' owner-update allowlist for events except lifecycle fields (those go through the dedicated transition maps below).
func eventUpdateMap(
    organizerName: String? = nil,
    title: String? = nil,
    normalizedTitle: String? = nil,
    description: String? = nil,
    category: EventCategory? = nil,
    imageUrl: String? = nil,
    venueName: String? = nil,
    address: Address? = nil,
    geo: GeoLocation? = nil,
    geohash: String? = nil,
    city: String? = nil,
    state: String? = nil,
    country: String? = nil,
    timezone: String? = nil,
    startAt: Date? = nil,
    endAt: Date? = nil,
    cost: Cost? = nil,
    ticketUrl: String? = nil,
    familyFriendly: Bool? = nil,
    ageRestriction: String? = nil,
    capacity: Int? = nil
) -> [String: Any] {
    var map: [String: Any] = ["updatedAt": FieldValue.serverTimestamp()]
    if let organizerName { map["organizerName"] = organizerName }
    if let title { map["title"] = title }
    if let normalizedTitle { map["normalizedTitle"] = normalizedTitle }
    if let description { map["description"] = description }
    if let category { map["category"] = category.rawValue }
    if let imageUrl { map["imageUrl"] = imageUrl }
    if let venueName { map["venueName"] = venueName }
    if let address { map["address"] = address.toWriteMap() }
    if let geo { map["geo"] = geo.toGeoPoint() }
    if let geohash { map["geohash"] = geohash }
    if let city { map["city"] = city }
    if let state { map["state"] = state }
    if let country { map["country"] = country }
    if let timezone { map["timezone"] = timezone }
    if let startAt { map["startAt"] = Timestamp(date: startAt) }
    if let endAt { map["endAt"] = Timestamp(date: endAt) }
    if let cost { map["cost"] = cost.toWriteMap() }
    if let ticketUrl { map["ticketUrl"] = ticketUrl }
    if let familyFriendly { map["familyFriendly"] = familyFriendly }
    if let ageRestriction { map["ageRestriction"] = ageRestriction }
    if let capacity { map["capacity"] = capacity }
    return map
}

func eventUnpublishMap() -> [String: Any] {
    ["status": EventStatus.unpublished.rawValue, "updatedAt": FieldValue.serverTimestamp()]
}

/// Soft-delete only — `firestore.rules` denies hard `delete` on every content collection.
func eventSoftDeleteMap() -> [String: Any] {
    ["status": EventStatus.removed.rawValue, "updatedAt": FieldValue.serverTimestamp()]
}

// MARK: - Specials

func specialUpdateMap(
    title: String? = nil,
    normalizedTitle: String? = nil,
    description: String? = nil,
    imageUrl: String? = nil,
    originalPrice: Double? = nil,
    offerPrice: Double? = nil,
    currency: String? = nil,
    couponCode: String? = nil,
    terms: String? = nil,
    startsAt: Date? = nil,
    expiresAt: Date? = nil,
    redemptionUrl: String? = nil,
    redemptionInstructions: String? = nil,
    inStore: Bool? = nil,
    online: Bool? = nil,
    quantityCap: Int? = nil,
    address: Address? = nil,
    geo: GeoLocation? = nil,
    geohash: String? = nil,
    city: String? = nil,
    state: String? = nil,
    country: String? = nil,
    timezone: String? = nil
) -> [String: Any] {
    var map: [String: Any] = ["updatedAt": FieldValue.serverTimestamp()]
    if let title { map["title"] = title }
    if let normalizedTitle { map["normalizedTitle"] = normalizedTitle }
    if let description { map["description"] = description }
    if let imageUrl { map["imageUrl"] = imageUrl }
    if let originalPrice { map["originalPrice"] = originalPrice }
    if let offerPrice { map["offerPrice"] = offerPrice }
    if let currency { map["currency"] = currency }
    if let couponCode { map["couponCode"] = couponCode }
    if let terms { map["terms"] = terms }
    if let startsAt { map["startsAt"] = Timestamp(date: startsAt) }
    if let expiresAt { map["expiresAt"] = Timestamp(date: expiresAt) }
    if let redemptionUrl { map["redemptionUrl"] = redemptionUrl }
    if let redemptionInstructions { map["redemptionInstructions"] = redemptionInstructions }
    if let inStore { map["inStore"] = inStore }
    if let online { map["online"] = online }
    if let quantityCap { map["quantityCap"] = quantityCap }
    if let address { map["address"] = address.toWriteMap() }
    if let geo { map["geo"] = geo.toGeoPoint() }
    if let geohash { map["geohash"] = geohash }
    if let city { map["city"] = city }
    if let state { map["state"] = state }
    if let country { map["country"] = country }
    if let timezone { map["timezone"] = timezone }
    return map
}

func specialUnpublishMap() -> [String: Any] {
    ["status": SpecialStatus.unpublished.rawValue, "updatedAt": FieldValue.serverTimestamp()]
}

func specialSoftDeleteMap() -> [String: Any] {
    ["status": SpecialStatus.removed.rawValue, "updatedAt": FieldValue.serverTimestamp()]
}
