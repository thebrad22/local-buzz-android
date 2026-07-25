package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountSummary
import kotlinx.coroutines.flow.Flow

/**
 * Account-home-facing facade over [UserRepository]/[PublicProfileRepository]
 * — combines the two into one [AccountSummary] read so the Account home and
 * Edit Profile screens don't each need to inject and `combine()` both
 * repositories themselves, and centralizes the "update just the public
 * profile fields" / "update just the private DOB+gender fields" calls Edit
 * Profile makes (the latter requires reading the full [com.localbuzz.app.domain.model.PrivateProfile]
 * first, since [UserRepository.updatePrivateProfile] takes a full field set,
 * not a partial patch — encapsulated here rather than duplicated per call site).
 *
 * Deliberately does **not** wrap [BlockRepository], [ProfileImageRepository],
 * or entitlement state — those are already single-purpose interfaces every
 * relevant screen injects directly (APP_SPEC.md/PROJECT_STATE.md decision
 * #37: prefer direct repository calls over ceremony where no real
 * orchestration is needed).
 */
interface AccountRepository {
    fun observeAccountSummary(uid: String): Flow<DomainResult<AccountSummary>>

    suspend fun updatePublicProfileDetails(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?,
    ): DomainResult<Unit>

    /** Reads the current [com.localbuzz.app.domain.model.PrivateProfile] and
     * re-submits it with only [dateOfBirth]/[gender] changed — see the class
     * doc comment for why a partial patch isn't possible at the
     * [UserRepository] layer. */
    suspend fun updatePrivateDetails(uid: String, dateOfBirth: String?, gender: String?): DomainResult<Unit>

    /** Direct field write to `users/{uid}/private/profile.recentLocationLabels`
     * — [UserRepository.updatePrivateProfile]'s write map has no parameter
     * for this field (see that mapper's doc comment), so Location Settings'
     * "recent locations" history is maintained here instead, bypassing
     * neither `firestore.rules` (already permits any owner field on this
     * document) nor any file outside this chunk's ownership. */
    suspend fun updateRecentLocationLabels(uid: String, labels: List<String>): DomainResult<Unit>
}
