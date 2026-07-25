package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.UserAccount
import kotlinx.coroutines.flow.Flow

/** Covers both `users/{uid}` and its `private/profile` subdocument — tightly coupled, both owner-scoped. */
interface UserRepository {
    suspend fun getUserAccount(uid: String): DomainResult<UserAccount>
    fun observeUserAccount(uid: String): Flow<DomainResult<UserAccount>>

    /** Kept for tests/emulator-seeding call sites only — real account
     * creation after registration/sign-in goes through
     * [provisionUserIfMissing], which builds the exact same validated
     * payload via `userAccountCreateMap`. */
    suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?): DomainResult<Unit>

    suspend fun updateUserAccountSelfService(
        uid: String,
        displayName: String? = null,
        photoUrl: String? = null,
        onboardingComplete: Boolean? = null,
    ): DomainResult<Unit>

    /** Creates `users/{uid}` and `publicProfiles/{uid}` directly (validated
     * by `firestore.rules`, see SECURITY.md §1.1) if either is missing —
     * idempotent, safe to call after every registration/first Google
     * sign-in even if the account already exists (AUTH_SETUP.md). */
    suspend fun provisionUserIfMissing(displayName: String?): DomainResult<Unit>

    /** Throttled to at most once per [com.localbuzz.app.domain.model.OnboardingProgress]-
     * unrelated session window (see the implementation's doc comment) —
     * never called on every screen render (APP_SPEC.md). */
    suspend fun updateLastActive(uid: String): DomainResult<Unit>

    suspend fun getPrivateProfile(uid: String): DomainResult<PrivateProfile>
    fun observePrivateProfile(uid: String): Flow<DomainResult<PrivateProfile>>
    suspend fun createPrivateProfile(uid: String): DomainResult<Unit>
    suspend fun updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: com.localbuzz.app.domain.model.GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String? = null,
        gender: String? = null,
    ): DomainResult<Unit>

    /**
     * The one atomic write onboarding's Completion step performs — updates
     * `users/{uid}/private/profile` (creating it if this is the first time),
     * `publicProfiles/{uid}`, and `users/{uid}.onboardingComplete = true` in
     * a single Firestore transaction, so a client crash or network drop
     * between documents never leaves onboarding half-applied. Safe to retry:
     * re-calling with the same arguments after a failure re-applies the same
     * field values rather than creating duplicate data.
     */
    suspend fun completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: com.localbuzz.app.domain.model.GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ): DomainResult<Unit>
}
