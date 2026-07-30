import Foundation

/// Combined view the Account home screen renders — deliberately excludes
/// anything from `PrivateProfile` (date of birth, gender, precise location)
/// per the Account/Privacy chunk's "do not show sensitive private-profile
/// details on the main account screen" requirement. Built by
/// `AccountRepository.observeAccountSummary` from `UserAccount` +
/// `PublicProfile` only; Pro/entitlement state is composed in separately at
/// the ViewModel layer, not here, so this repository stays billing-agnostic.
/// Mirrors Android's `AccountSummary`.
struct AccountSummary {
    let uid: String
    let displayName: String?
    let photoUrl: String?
    let bio: String?
    let approximateAreaLabel: String?
    let supporterBadge: Bool
    let roles: Set<UserRole>
    let isBusinessOwner: Bool
    let accountStatus: AccountStatus
}
