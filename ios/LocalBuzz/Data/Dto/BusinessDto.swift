import FirebaseFirestore
import Foundation

/// Mirrors Android's `SocialLinksDto`.
struct SocialLinksDto: Codable {
    var facebook: String?
    var instagram: String?
    var x: String?
    var tiktok: String?
    var youtube: String?
    var linkedin: String?
}

/// Mirrors Android's `OpeningIntervalDto`.
struct OpeningIntervalDto: Codable {
    var opensAt: String = ""
    var closesAt: String = ""
}

/// Mirrors Android's `DayHoursDto`.
struct DayHoursDto: Codable {
    var closed: Bool = true
    var intervals: [OpeningIntervalDto] = []
}

/// Mirrors Android's `SpecialHoursOverrideDto`.
struct SpecialHoursOverrideDto: Codable {
    var date: String = ""
    var closed: Bool = true
    var intervals: [OpeningIntervalDto] = []
}

/// Mirrors Android's `BusinessHoursDto`.
struct BusinessHoursDto: Codable {
    var timezone: String = ""
    var weekly: [String: DayHoursDto] = [:]
    var specialHours: [SpecialHoursOverrideDto] = []
}

/// `Codable` mirror of `businesses/{businessId}`. Mirrors Android's `BusinessDto`.
struct BusinessDto: Codable {
    static let currentSchemaVersion = 1

    @DocumentID var id: String?
    var schemaVersion: Int = BusinessDto.currentSchemaVersion
    var ownerUid: String = ""
    var managerUids: [String] = []
    var name: String = ""
    var normalizedName: String = ""
    var slug: String = ""
    var category: String = ""
    var description: String?
    var email: String?
    var phone: String?
    var websiteUrl: String?
    var socialLinks: SocialLinksDto = SocialLinksDto()
    var address: AddressDto?
    var geo: GeoPoint?
    var geohash: String?
    var city: String?
    var state: String?
    var country: String?
    var timezone: String?
    var hours: BusinessHoursDto?
    var logoUrl: String?
    var coverImageUrl: String?
    var verificationStatus: String = "unverified"
    var verificationMethod: String?
    var status: String = "draft"
    var profileCompleteness: Int = 0
    var createdAt: Timestamp?
    var updatedAt: Timestamp?
    var publishedAt: Timestamp?
}
