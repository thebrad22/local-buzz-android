import Foundation

/// `publicProfiles/{uid}` — the subset of profile data safe for other users
/// to read (Buzz attribution, etc.). `supporterBadge` is server-written only
/// — a client can never grant itself the badge (`SECURITY.md`). Must never
/// contain exact location, email, date of birth, gender, phone number, or
/// any private setting — see `PrivateProfile` for those. Mirrors Android's
/// `PublicProfile`.
struct PublicProfile {
    static let maxBioLength = 280
    static let maxDisplayNameLength = 60

    let uid: String
    let schemaVersion: Int
    let displayName: String?
    let photoUrl: String?
    let bio: String?
    let approximateAreaLabel: String?
    let supporterBadge: Bool
    let createdAt: Date?
    let updatedAt: Date?
}
