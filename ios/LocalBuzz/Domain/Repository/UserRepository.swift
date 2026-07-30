import Foundation

/// Covers both `users/{uid}` and its `private/profile` subdocument — tightly
/// coupled, both owner-scoped. Mirrors Android's `UserRepository`.
protocol UserRepository {
    func getUserAccount(uid: String) async -> DomainResult<UserAccount>
    func observeUserAccount(uid: String) -> AsyncStream<DomainResult<UserAccount>>

    /// Kept for tests/emulator-seeding call sites only — real account
    /// creation after registration/sign-in goes through
    /// `provisionUserIfMissing`, which builds the exact same validated
    /// payload via `userAccountCreateMap`.
    func createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) async -> DomainResult<Void>

    func updateUserAccountSelfService(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        onboardingComplete: Bool?
    ) async -> DomainResult<Void>

    /// Creates `users/{uid}` and `publicProfiles/{uid}` directly (validated
    /// by `firestore.rules`, see `SECURITY.md` §1.1) if either is missing —
    /// idempotent, safe to call after every registration/first Google or
    /// Apple sign-in even if the account already exists (`AUTH_SETUP.md`).
    func provisionUserIfMissing(displayName: String?) async -> DomainResult<Void>

    /// Throttled to at most once per several hours (see the implementation's
    /// doc comment) — never called on every screen render (`APP_SPEC.md`).
    func updateLastActive(uid: String) async -> DomainResult<Void>

    func getPrivateProfile(uid: String) async -> DomainResult<PrivateProfile>
    func observePrivateProfile(uid: String) -> AsyncStream<DomainResult<PrivateProfile>>
    func createPrivateProfile(uid: String) async -> DomainResult<Void>
    func updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: [String],
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?
    ) async -> DomainResult<Void>

    /// The one atomic write onboarding's Completion step performs — updates
    /// `users/{uid}/private/profile` (creating it if this is the first time),
    /// `publicProfiles/{uid}`, and `users/{uid}.onboardingComplete = true` in
    /// a single Firestore transaction, so a client crash or network drop
    /// between documents never leaves onboarding half-applied. Safe to
    /// retry: re-calling with the same arguments after a failure re-applies
    /// the same field values rather than creating duplicate data.
    func completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: [String],
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?
    ) async -> DomainResult<Void>
}
