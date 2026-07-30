import Foundation

/// Mirrors Android's `SpecialStatus`.
enum SpecialStatus: String, Codable {
    case draft, published, expired, unpublished, removed, unknown

    static func fromValue(_ value: String?) -> SpecialStatus {
        SpecialStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// `specials/{specialId}`. `sponsored` and `popularityScore` are always
/// server-controlled — never taken from client input (SECURITY.md). Mirrors
/// Android's `Special`.
struct Special: Identifiable {
    let id: String
    let schemaVersion: Int
    let ownerUid: String
    let businessId: String
    let title: String
    let normalizedTitle: String
    let description: String?
    let imageUrl: String?
    let originalPrice: Double?
    let offerPrice: Double?
    let currency: String?
    let couponCode: String?
    let terms: String?
    let startsAt: Date
    let expiresAt: Date
    let redemptionUrl: String?
    let redemptionInstructions: String?
    let inStore: Bool
    let online: Bool
    let quantityCap: Int?
    let address: Address?
    let geo: GeoLocation?
    let geohash: String?
    let city: String?
    let state: String?
    let country: String?
    let timezone: String?
    let status: SpecialStatus
    let sponsored: Bool
    let popularityScore: Double
    let createdAt: Date?
    let updatedAt: Date?
    let publishedAt: Date?

    static let maxTitleLength = 150
    static let maxDescriptionLength = 3000
    static let maxCouponCodeLength = 40
    static let approvedUrlSchemes: Set<String> = ["http", "https"]
}
