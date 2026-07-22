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

    /** Only used by [com.localbuzz.app.data.repository.UserRepositoryImpl]'s
     * fallback path — real account creation goes through
     * [provisionUserIfMissing] (a trusted Cloud Function), since
     * `firestore.rules` denies clients creating `users/{uid}` directly (see
     * SECURITY.md). Kept for tests/emulator-seeding call sites only. */
    suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?): DomainResult<Unit>

    suspend fun updateUserAccountSelfService(
        uid: String,
        displayName: String? = null,
        photoUrl: String? = null,
        onboardingComplete: Boolean? = null,
    ): DomainResult<Unit>

    /** Calls the trusted `provisionUserProfile` callable — idempotent, safe
     * to call after every registration/first Google sign-in even if the
     * account already exists (AUTH_SETUP.md). */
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
    ): DomainResult<Unit>
}
