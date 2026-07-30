import Foundation

/// Mirrors Android's `PublicProfileRepository`.
protocol PublicProfileRepository {
    func getPublicProfile(uid: String) async -> DomainResult<PublicProfile>
    func observePublicProfile(uid: String) -> AsyncStream<DomainResult<PublicProfile>>

    /// Fallback-only — see `UserRepository.createUserAccount`'s doc comment;
    /// real creation goes through `provisionUserIfMissing`
    /// (`firestore.rules` denies clients creating `publicProfiles/{uid}`
    /// as a bare, unvalidated write outside that path).
    func createPublicProfile(uid: String, displayName: String?, photoUrl: String?) async -> DomainResult<Void>
    func updatePublicProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?
    ) async -> DomainResult<Void>
}
