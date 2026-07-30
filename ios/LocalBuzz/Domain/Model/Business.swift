import Foundation

/// Mirrors Android's `BusinessVerificationStatus`.
enum BusinessVerificationStatus: String, Codable {
    case unverified, pending, verified, rejected, suspended, unknown

    static func fromValue(_ value: String?) -> BusinessVerificationStatus {
        BusinessVerificationStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `BusinessVerificationMethod`.
enum BusinessVerificationMethod: String, Codable {
    case domainEmail = "domain_email"
    case phone
    case document
    case manual
    case unknown

    static func fromValue(_ value: String?) -> BusinessVerificationMethod {
        BusinessVerificationMethod(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `BusinessStatus`.
enum BusinessStatus: String, Codable {
    case draft, active, inactive, suspended, deleted, unknown

    static func fromValue(_ value: String?) -> BusinessStatus {
        BusinessStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// Only these keys are ever accepted — matches `firestore.rules`'
/// `hasOnlyAllowedFields` check for this nested object. Mirrors Android's `SocialLinks`.
struct SocialLinks {
    var facebook: String?
    var instagram: String?
    var x: String?
    var tiktok: String?
    var youtube: String?
    var linkedin: String?

    init(
        facebook: String? = nil, instagram: String? = nil, x: String? = nil,
        tiktok: String? = nil, youtube: String? = nil, linkedin: String? = nil
    ) {
        self.facebook = facebook
        self.instagram = instagram
        self.x = x
        self.tiktok = tiktok
        self.youtube = youtube
        self.linkedin = linkedin
    }
}

/// Mirrors Android's `OpeningInterval`.
struct OpeningInterval {
    let opensAt: String
    let closesAt: String
}

/// Mirrors Android's `DayHours`.
struct DayHours {
    var closed: Bool = true
    var intervals: [OpeningInterval] = []
}

/// Mirrors Android's `SpecialHoursOverride`.
struct SpecialHoursOverride {
    let date: String
    let closed: Bool
    var intervals: [OpeningInterval] = []
}

/// `weekly` keys are lowercase weekday names: monday..sunday. Mirrors
/// Android's `BusinessHours`.
struct BusinessHours {
    let timezone: String
    let weekly: [String: DayHours]
    var specialHours: [SpecialHoursOverride] = []

    static let weekdays = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]
}

/// `businesses/{businessId}`. `verificationStatus`, `verificationMethod`, and
/// `status`-as-`suspended` are server/admin-only writes — an owner can never
/// self-verify or un-suspend (SECURITY.md). `managerUids` changes go through
/// a trusted backend workflow, not a direct client array update. Mirrors
/// Android's `Business`.
struct Business: Identifiable {
    let id: String
    let schemaVersion: Int
    let ownerUid: String
    let managerUids: [String]
    let name: String
    let normalizedName: String
    let slug: String
    let category: String
    let description: String?
    let email: String?
    let phone: String?
    let websiteUrl: String?
    let socialLinks: SocialLinks
    let address: Address?
    let geo: GeoLocation?
    let geohash: String?
    let city: String?
    let state: String?
    let country: String?
    let timezone: String?
    let hours: BusinessHours?
    let logoUrl: String?
    let coverImageUrl: String?
    let verificationStatus: BusinessVerificationStatus
    let verificationMethod: BusinessVerificationMethod?
    let status: BusinessStatus
    let profileCompleteness: Int
    let createdAt: Date?
    let updatedAt: Date?
    let publishedAt: Date?

    static let maxNameLength = 120
    static let maxDescriptionLength = 2000
}

/// Mirrors Android's `BusinessVerificationRequestMethod`.
enum BusinessVerificationRequestMethod: String, Codable {
    case domainEmail = "domain_email"
    case phone
    case document
    case manual
    case unknown

    static func fromValue(_ value: String?) -> BusinessVerificationRequestMethod {
        BusinessVerificationRequestMethod(rawValue: value ?? "") ?? .unknown
    }
}

/// Mirrors Android's `BusinessVerificationRequestStatus`.
enum BusinessVerificationRequestStatus: String, Codable {
    case pending, approved, rejected, cancelled, unknown

    static func fromValue(_ value: String?) -> BusinessVerificationRequestStatus {
        BusinessVerificationRequestStatus(rawValue: value ?? "") ?? .unknown
    }
}

/// `businessVerificationRequests/{requestId}`. `reviewerUid`/`reviewReason`/
/// `status` transitions to approved/rejected are server/admin-only — the
/// requester can read but never approve their own request (SECURITY.md).
/// Mirrors Android's `BusinessVerificationRequest`.
struct BusinessVerificationRequest: Identifiable {
    let id: String
    let schemaVersion: Int
    let businessId: String
    let requesterUid: String
    let method: BusinessVerificationRequestMethod
    let businessEmail: String?
    let businessPhone: String?
    let evidenceStoragePath: String?
    let notes: String?
    let status: BusinessVerificationRequestStatus
    let reviewerUid: String?
    let reviewReason: String?
    let createdAt: Date?
    let updatedAt: Date?
    let reviewedAt: Date?

    static let maxNotesLength = 1000
}
