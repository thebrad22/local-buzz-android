package com.localbuzz.app.domain.model

/**
 * Combined view the Account home screen renders — deliberately excludes
 * anything from [PrivateProfile] (date of birth, gender, precise location)
 * per the Account/Privacy chunk's "do not show sensitive private-profile
 * details on the main account screen" requirement. Built by
 * `AccountRepository.observeAccountSummary` from [UserAccount] +
 * [PublicProfile] only; Pro/entitlement state is composed in separately at
 * the ViewModel layer from `RevenueCatEntitlementRepository`, not here, so
 * this repository stays billing-agnostic.
 */
data class AccountSummary(
    val uid: String,
    val displayName: String?,
    val photoUrl: String?,
    val bio: String?,
    val approximateAreaLabel: String?,
    val supporterBadge: Boolean,
    val roles: Set<UserRole>,
    val isBusinessOwner: Boolean,
    val accountStatus: AccountStatus,
)
