import FirebaseFirestore
import Foundation

/// Mirrors Android's `EventMapper.kt`.

extension CostDto {
    func toDomain() -> Cost { Cost(type: CostType.fromValue(type), minAmount: minAmount, maxAmount: maxAmount, currency: currency, displayLabel: displayLabel) }
}
extension Cost {
    func toDto() -> CostDto { CostDto(type: type.rawValue, minAmount: minAmount, maxAmount: maxAmount, currency: currency, displayLabel: displayLabel) }

    func toWriteMap() -> [String: Any?] {
        ["type": type.rawValue, "minAmount": minAmount, "maxAmount": maxAmount, "currency": currency, "displayLabel": displayLabel]
    }
}

extension EventDto {
    func toDomain() -> Event {
        guard let startAtTimestamp = startAt else {
            preconditionFailure("Event \(id ?? "") is missing required startAt")
        }
        return Event(
            id: id ?? "",
            schemaVersion: schemaVersion,
            ownerUid: ownerUid,
            businessId: businessId,
            organizerName: organizerName,
            title: title,
            normalizedTitle: normalizedTitle,
            description: description,
            category: EventCategory.fromValue(category),
            imageUrl: imageUrl,
            venueName: venueName,
            address: address?.toDomain(),
            geo: geo?.toGeoLocation(),
            geohash: geohash,
            city: city,
            state: state,
            country: country,
            timezone: timezone,
            startAt: startAtTimestamp.dateValue(),
            endAt: endAt?.dateValue(),
            recurrence: recurrence,
            cost: cost?.toDomain(),
            ticketUrl: ticketUrl,
            familyFriendly: familyFriendly,
            ageRestriction: ageRestriction,
            capacity: capacity,
            sourceType: SourceType.fromValue(sourceType),
            sourceUrl: sourceUrl,
            sourceName: sourceName,
            sourceRetrievedAt: sourceRetrievedAt?.dateValue(),
            sourceConfidence: sourceConfidence,
            verificationStatus: EventVerificationStatus.fromValue(verificationStatus),
            status: EventStatus.fromValue(status),
            sponsored: sponsored,
            popularityScore: popularityScore,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue(),
            publishedAt: publishedAt?.dateValue(),
            cancelledAt: cancelledAt?.dateValue()
        )
    }
}

/// Fields a business owner/manager may set when drafting a new event.
/// `sourceType`/`sourceUrl`/`sourceName`/`sourceConfidence`/`verificationStatus`/
/// `sponsored`/`popularityScore` are always forced to their client-safe
/// defaults here — never taken from caller input (SECURITY.md).
func eventCreateMap(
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
) -> [String: Any?] {
    precondition(!title.trimmingCharacters(in: .whitespaces).isEmpty && title.count <= Event.maxTitleLength,
                 "title must be 1..\(Event.maxTitleLength) characters")
    if let description {
        precondition(description.count <= Event.maxDescriptionLength, "description must be at most \(Event.maxDescriptionLength) characters")
    }
    if let endAt {
        precondition(endAt > startAt, "endAt must be after startAt")
    }
    if let ticketUrl {
        requireApprovedUrlScheme(ticketUrl)
    }

    return [
        "schemaVersion": EventDto.currentSchemaVersion,
        "ownerUid": ownerUid,
        "businessId": businessId,
        "organizerName": organizerName,
        "title": title,
        "normalizedTitle": normalizedTitle,
        "description": description,
        "category": category.rawValue,
        "imageUrl": imageUrl,
        "venueName": venueName,
        "address": address?.toWriteMap(),
        "geo": geo?.toGeoPoint(),
        "geohash": geohash,
        "city": city,
        "state": state,
        "country": country,
        "timezone": timezone,
        "startAt": Timestamp(date: startAt),
        "endAt": endAt.map { Timestamp(date: $0) },
        "recurrence": nil,
        "cost": cost?.toWriteMap(),
        "ticketUrl": ticketUrl,
        "familyFriendly": familyFriendly,
        "ageRestriction": ageRestriction,
        "capacity": capacity,
        "sourceType": SourceType.business.rawValue,
        "sourceUrl": nil,
        "sourceName": nil,
        "sourceRetrievedAt": nil,
        "sourceConfidence": nil,
        "verificationStatus": EventVerificationStatus.unverified.rawValue,
        "status": EventStatus.draft.rawValue,
        "sponsored": false,
        "popularityScore": 0.0,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "publishedAt": nil,
        "cancelledAt": nil,
    ]
}

/// A Gemini-discovered event, auto-published straight to `status = 'published'`
/// (skipping the normal draft/verification gate) so it appears in Home/Explore
/// without a claim step — mirrors `businessDiscoveryCreateMap`'s reasoning and
/// known gaps exactly, adapted for events.
func eventDiscoveryCreateMap(
    ownerUid: String,
    title: String,
    normalizedTitle: String,
    description: String?,
    category: EventCategory,
    organizerName: String?,
    venueName: String?,
    geo: GeoLocation?,
    geohash: String?,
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
) -> [String: Any?] {
    precondition(!title.trimmingCharacters(in: .whitespaces).isEmpty && title.count <= Event.maxTitleLength,
                 "title must be 1..\(Event.maxTitleLength) characters")
    if let description {
        precondition(description.count <= Event.maxDescriptionLength, "description must be at most \(Event.maxDescriptionLength) characters")
    }
    if let endAt {
        precondition(endAt > startAt, "endAt must be after startAt")
    }

    return [
        "schemaVersion": EventDto.currentSchemaVersion,
        "ownerUid": ownerUid,
        "businessId": nil,
        "organizerName": organizerName,
        "title": title,
        "normalizedTitle": normalizedTitle,
        "description": description,
        "category": category.rawValue,
        "imageUrl": nil,
        "venueName": venueName,
        "address": nil,
        "geo": geo?.toGeoPoint(),
        "geohash": geohash,
        "city": city,
        "state": state,
        "country": country,
        "timezone": nil,
        "startAt": Timestamp(date: startAt),
        "endAt": endAt.map { Timestamp(date: $0) },
        "recurrence": nil,
        "cost": cost?.toWriteMap(),
        "ticketUrl": ticketUrl,
        "familyFriendly": nil,
        "ageRestriction": nil,
        "capacity": nil,
        "sourceType": SourceType.external.rawValue,
        "sourceUrl": sourceUrl,
        "sourceName": sourceName,
        "sourceRetrievedAt": FieldValue.serverTimestamp(),
        "sourceConfidence": confidence,
        "verificationStatus": EventVerificationStatus.unverified.rawValue,
        "status": EventStatus.published.rawValue,
        "sponsored": false,
        "popularityScore": 0.0,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "publishedAt": FieldValue.serverTimestamp(),
        "cancelledAt": nil,
        "source": "gemini_discovery",
    ]
}

/// Publishing is just a status + publishedAt transition — no other field changes.
func eventPublishMap() -> [String: Any] {
    ["status": EventStatus.published.rawValue, "publishedAt": FieldValue.serverTimestamp(), "updatedAt": FieldValue.serverTimestamp()]
}

func eventCancelMap() -> [String: Any] {
    ["status": EventStatus.cancelled.rawValue, "cancelledAt": FieldValue.serverTimestamp(), "updatedAt": FieldValue.serverTimestamp()]
}

private func requireApprovedUrlScheme(_ url: String) {
    let scheme = url.components(separatedBy: "://").first ?? ""
    precondition(Event.approvedUrlSchemes.contains(scheme.lowercased()), "URL must use http or https: \(url)")
}
