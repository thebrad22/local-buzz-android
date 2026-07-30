import Foundation

/// Client display only — never trust this for authorization (see
/// `SECURITY.md`); custom claims are authoritative. Mirrors Android's `UserRole`.
enum UserRole: String {
    case user
    case businessOwner = "business_owner"
    case businessManager = "business_manager"
    case moderator
    case admin
    case unknown

    static func fromValue(_ value: String?) -> UserRole {
        guard let value else { return .unknown }
        return UserRole(rawValue: value) ?? .unknown
    }
}

/// Mirrors Android's `AccountStatus`.
enum AccountStatus: String {
    case active
    case suspended
    case disabled
    case deletionPending = "deletion_pending"
    case deleted
    case unknown

    static func fromValue(_ value: String?) -> AccountStatus {
        guard let value else { return .unknown }
        return AccountStatus(rawValue: value) ?? .unknown
    }
}

/// `users/{uid}` — the public-within-the-backend account document. Never the
/// source of truth for privileged authorization (see `UserRole`'s doc);
/// custom claims are. Public discovery never depends on this document — see
/// `PublicProfile` instead. Mirrors Android's `UserAccount`.
struct UserAccount {
    let uid: String
    let schemaVersion: Int
    let email: String?
    let displayName: String?
    let photoUrl: String?
    let roles: Set<UserRole>
    let onboardingComplete: Bool
    let accountStatus: AccountStatus
    let isBusinessOwner: Bool
    let createdAt: Date?
    let updatedAt: Date?
    let lastActiveAt: Date?
}
