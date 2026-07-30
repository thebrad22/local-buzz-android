import FirebaseFirestore
import Foundation

/// Mirrors Android's `BusinessMapper.kt`.

extension OpeningIntervalDto {
    func toDomain() -> OpeningInterval { OpeningInterval(opensAt: opensAt, closesAt: closesAt) }
}
extension OpeningInterval {
    func toDto() -> OpeningIntervalDto { OpeningIntervalDto(opensAt: opensAt, closesAt: closesAt) }
}

extension DayHoursDto {
    func toDomain() -> DayHours { DayHours(closed: closed, intervals: intervals.map { $0.toDomain() }) }
}
extension DayHours {
    func toDto() -> DayHoursDto { DayHoursDto(closed: closed, intervals: intervals.map { $0.toDto() }) }
}

extension SpecialHoursOverrideDto {
    func toDomain() -> SpecialHoursOverride {
        SpecialHoursOverride(date: date, closed: closed, intervals: intervals.map { $0.toDomain() })
    }
}
extension SpecialHoursOverride {
    func toDto() -> SpecialHoursOverrideDto {
        SpecialHoursOverrideDto(date: date, closed: closed, intervals: intervals.map { $0.toDto() })
    }
}

extension BusinessHoursDto {
    func toDomain() -> BusinessHours {
        BusinessHours(timezone: timezone, weekly: weekly.mapValues { $0.toDomain() }, specialHours: specialHours.map { $0.toDomain() })
    }
}
extension BusinessHours {
    func toDto() -> BusinessHoursDto {
        BusinessHoursDto(timezone: timezone, weekly: weekly.mapValues { $0.toDto() }, specialHours: specialHours.map { $0.toDto() })
    }

    func toWriteMap() -> [String: Any] {
        [
            "timezone": timezone,
            "weekly": weekly.mapValues { dayHours -> [String: Any] in
                [
                    "closed": dayHours.closed,
                    "intervals": dayHours.intervals.map { ["opensAt": $0.opensAt, "closesAt": $0.closesAt] },
                ]
            },
            "specialHours": specialHours.map { override -> [String: Any] in
                [
                    "date": override.date,
                    "closed": override.closed,
                    "intervals": override.intervals.map { ["opensAt": $0.opensAt, "closesAt": $0.closesAt] },
                ]
            },
        ]
    }
}

extension SocialLinksDto {
    func toDomain() -> SocialLinks {
        SocialLinks(facebook: facebook, instagram: instagram, x: x, tiktok: tiktok, youtube: youtube, linkedin: linkedin)
    }
}
extension SocialLinks {
    func toDto() -> SocialLinksDto {
        SocialLinksDto(facebook: facebook, instagram: instagram, x: x, tiktok: tiktok, youtube: youtube, linkedin: linkedin)
    }
}

private func socialLinksWriteMap(_ socialLinks: SocialLinks) -> [String: Any?] {
    [
        "facebook": socialLinks.facebook, "instagram": socialLinks.instagram, "x": socialLinks.x,
        "tiktok": socialLinks.tiktok, "youtube": socialLinks.youtube, "linkedin": socialLinks.linkedin,
    ]
}

extension BusinessDto {
    func toDomain() -> Business {
        Business(
            id: id ?? "",
            schemaVersion: schemaVersion,
            ownerUid: ownerUid,
            managerUids: managerUids,
            name: name,
            normalizedName: normalizedName,
            slug: slug,
            category: category,
            description: description,
            email: email,
            phone: phone,
            websiteUrl: websiteUrl,
            socialLinks: socialLinks.toDomain(),
            address: address?.toDomain(),
            geo: geo?.toGeoLocation(),
            geohash: geohash,
            city: city,
            state: state,
            country: country,
            timezone: timezone,
            hours: hours?.toDomain(),
            logoUrl: logoUrl,
            coverImageUrl: coverImageUrl,
            verificationStatus: BusinessVerificationStatus.fromValue(verificationStatus),
            verificationMethod: verificationMethod.map { BusinessVerificationMethod.fromValue($0) },
            status: BusinessStatus.fromValue(status),
            profileCompleteness: profileCompleteness,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue(),
            publishedAt: publishedAt?.dateValue()
        )
    }
}

/// Fields an owner may set when registering a new business. Never includes
/// `verificationStatus`/`verificationMethod` (forced to unverified/null),
/// `managerUids` (empty; changes go through a trusted backend workflow), or
/// `status` (forced to draft) — see SECURITY.md.
func businessCreateMap(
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
) -> [String: Any?] {
    precondition(!name.trimmingCharacters(in: .whitespaces).isEmpty && name.count <= Business.maxNameLength,
                 "name must be 1..\(Business.maxNameLength) characters")

    return [
        "schemaVersion": BusinessDto.currentSchemaVersion,
        "ownerUid": ownerUid,
        "managerUids": [String](),
        "name": name,
        "normalizedName": normalizedName,
        "slug": slug,
        "category": category,
        "description": description,
        "email": email,
        "phone": phone,
        "websiteUrl": websiteUrl,
        "socialLinks": socialLinksWriteMap(socialLinks),
        "address": address?.toWriteMap(),
        "geo": geo?.toGeoPoint(),
        "geohash": geohash,
        "city": city,
        "state": state,
        "country": country,
        "timezone": timezone,
        "logoUrl": nil,
        "coverImageUrl": nil,
        "verificationStatus": BusinessVerificationStatus.unverified.rawValue,
        "verificationMethod": nil,
        "status": BusinessStatus.draft.rawValue,
        "profileCompleteness": 0,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "publishedAt": nil,
    ]
}

/// A Gemini-discovered business, auto-published straight to `status = 'active'`
/// (skipping the normal draft/verification gate) so it appears in Home/Explore
/// without a claim step — see `firestore.rules`' `businesses` `create` rule
/// discovery branch, which only allows this when `source == 'gemini_discovery'`.
/// Still `verificationStatus = 'unverified'`: nothing here claims LocalBuzz has
/// confirmed these facts, only that Gemini's grounded search found them.
func businessDiscoveryCreateMap(
    ownerUid: String,
    name: String,
    normalizedName: String,
    slug: String,
    category: String,
    description: String?,
    email: String?,
    phone: String?,
    websiteUrl: String?,
    geo: GeoLocation?,
    geohash: String?,
    city: String?,
    state: String?,
    country: String?,
    sourceUrl: String,
    sourceName: String,
    confidence: Double,
    hours: BusinessHours? = nil
) -> [String: Any?] {
    precondition(!name.trimmingCharacters(in: .whitespaces).isEmpty && name.count <= Business.maxNameLength,
                 "name must be 1..\(Business.maxNameLength) characters")

    return [
        "schemaVersion": BusinessDto.currentSchemaVersion,
        "ownerUid": ownerUid,
        "managerUids": [String](),
        "name": name,
        "normalizedName": normalizedName,
        "slug": slug,
        "category": category,
        "description": description,
        "email": email,
        "phone": phone,
        "websiteUrl": websiteUrl,
        "socialLinks": socialLinksWriteMap(SocialLinks()),
        "address": nil,
        "geo": geo?.toGeoPoint(),
        "geohash": geohash,
        "city": city,
        "state": state,
        "country": country,
        "timezone": nil,
        "hours": hours?.toWriteMap(),
        "logoUrl": nil,
        "coverImageUrl": nil,
        "verificationStatus": BusinessVerificationStatus.unverified.rawValue,
        "verificationMethod": nil,
        "status": BusinessStatus.active.rawValue,
        "profileCompleteness": 0,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "publishedAt": FieldValue.serverTimestamp(),
        "source": "gemini_discovery",
        "sourceUrl": sourceUrl,
        "sourceName": sourceName,
        "sourceConfidence": confidence,
    ]
}

/// Owner/manager-editable profile fields — verification/status/managerUids are never included here.
func businessProfileUpdateMap(
    name: String?,
    description: String?,
    email: String?,
    phone: String?,
    websiteUrl: String?,
    socialLinks: SocialLinks?,
    address: Address?,
    logoUrl: String?,
    coverImageUrl: String?
) -> [String: Any] {
    if let name {
        precondition(!name.trimmingCharacters(in: .whitespaces).isEmpty && name.count <= Business.maxNameLength,
                     "name must be 1..\(Business.maxNameLength) characters")
    }
    if let description {
        precondition(description.count <= Business.maxDescriptionLength,
                     "description must be at most \(Business.maxDescriptionLength) characters")
    }

    var map: [String: Any] = ["updatedAt": FieldValue.serverTimestamp()]
    if let name { map["name"] = name }
    if let description { map["description"] = description }
    if let email { map["email"] = email }
    if let phone { map["phone"] = phone }
    if let websiteUrl { map["websiteUrl"] = websiteUrl }
    if let socialLinks { map["socialLinks"] = socialLinksWriteMap(socialLinks) }
    if let address { map["address"] = address.toWriteMap() }
    if let logoUrl { map["logoUrl"] = logoUrl }
    if let coverImageUrl { map["coverImageUrl"] = coverImageUrl }
    return map
}
