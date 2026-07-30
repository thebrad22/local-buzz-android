import FirebaseFirestore
import Foundation

/// Mirrors Android's `SpecialMapper.kt`.

extension SpecialDto {
    func toDomain() -> Special {
        guard let startsAtTimestamp = startsAt else {
            preconditionFailure("Special \(id ?? "") is missing required startsAt")
        }
        guard let expiresAtTimestamp = expiresAt else {
            preconditionFailure("Special \(id ?? "") is missing required expiresAt")
        }
        return Special(
            id: id ?? "",
            schemaVersion: schemaVersion,
            ownerUid: ownerUid,
            businessId: businessId,
            title: title,
            normalizedTitle: normalizedTitle,
            description: description,
            imageUrl: imageUrl,
            originalPrice: originalPrice,
            offerPrice: offerPrice,
            currency: currency,
            couponCode: couponCode,
            terms: terms,
            startsAt: startsAtTimestamp.dateValue(),
            expiresAt: expiresAtTimestamp.dateValue(),
            redemptionUrl: redemptionUrl,
            redemptionInstructions: redemptionInstructions,
            inStore: inStore,
            online: online,
            quantityCap: quantityCap,
            address: address?.toDomain(),
            geo: geo?.toGeoLocation(),
            geohash: geohash,
            city: city,
            state: state,
            country: country,
            timezone: timezone,
            status: SpecialStatus.fromValue(status),
            sponsored: sponsored,
            popularityScore: popularityScore,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue(),
            publishedAt: publishedAt?.dateValue()
        )
    }
}

/// `sponsored`/`popularityScore` are always forced to client-safe defaults — never taken from caller input.
func specialCreateMap(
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
) -> [String: Any?] {
    precondition(!title.trimmingCharacters(in: .whitespaces).isEmpty && title.count <= Special.maxTitleLength,
                 "title must be 1..\(Special.maxTitleLength) characters")
    precondition(expiresAt > startsAt, "expiresAt must be after startsAt")
    if let originalPrice { precondition(originalPrice >= 0, "originalPrice must be non-negative") }
    if let offerPrice { precondition(offerPrice >= 0, "offerPrice must be non-negative") }
    precondition((couponCode?.count ?? 0) <= Special.maxCouponCodeLength,
                 "couponCode must be at most \(Special.maxCouponCodeLength) characters")
    if let redemptionUrl {
        let scheme = redemptionUrl.components(separatedBy: "://").first ?? ""
        precondition(Special.approvedUrlSchemes.contains(scheme.lowercased()), "redemptionUrl must use http or https: \(redemptionUrl)")
    }

    return [
        "schemaVersion": SpecialDto.currentSchemaVersion,
        "ownerUid": ownerUid,
        "businessId": businessId,
        "title": title,
        "normalizedTitle": normalizedTitle,
        "description": description,
        "imageUrl": imageUrl,
        "originalPrice": originalPrice,
        "offerPrice": offerPrice,
        "currency": currency,
        "couponCode": couponCode,
        "terms": terms,
        "startsAt": Timestamp(date: startsAt),
        "expiresAt": Timestamp(date: expiresAt),
        "redemptionUrl": redemptionUrl,
        "redemptionInstructions": redemptionInstructions,
        "inStore": inStore,
        "online": online,
        "quantityCap": quantityCap,
        "address": address?.toWriteMap(),
        "geo": geo?.toGeoPoint(),
        "geohash": geohash,
        "city": city,
        "state": state,
        "country": country,
        "timezone": timezone,
        "status": SpecialStatus.draft.rawValue,
        "sponsored": false,
        "popularityScore": 0.0,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "publishedAt": nil,
    ]
}

func specialPublishMap() -> [String: Any] {
    ["status": SpecialStatus.published.rawValue, "publishedAt": FieldValue.serverTimestamp(), "updatedAt": FieldValue.serverTimestamp()]
}
