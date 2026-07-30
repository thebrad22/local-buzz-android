import Foundation

/// Account-home-facing facade over `UserRepository`/`PublicProfileRepository`
/// — combines the two into one `AccountSummary` read so the Account home and
/// Edit Profile screens don't each need to inject and combine both
/// repositories themselves, and centralizes the "update just the public
/// profile fields" / "update just the private DOB+gender fields" calls Edit
/// Profile makes (the latter requires reading the full `PrivateProfile`
/// first, since `UserRepository.updatePrivateProfile` takes a full field
/// set, not a partial patch — encapsulated here rather than duplicated per
/// call site).
///
/// Deliberately does **not** wrap block/profile-image/entitlement state —
/// those are already single-purpose interfaces every relevant screen injects
/// directly (`PROJECT_STATE.md` decision #37: prefer direct repository calls
/// over ceremony where no real orchestration is needed). Mirrors Android's
/// `AccountRepository`.
protocol AccountRepository {
    func observeAccountSummary(uid: String) -> AsyncStream<DomainResult<AccountSummary>>

    func updatePublicProfileDetails(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?
    ) async -> DomainResult<Void>

    /// Reads the current `PrivateProfile` and re-submits it with only
    /// `dateOfBirth`/`gender` changed — see the protocol doc comment for why
    /// a partial patch isn't possible at the `UserRepository` layer.
    func updatePrivateDetails(uid: String, dateOfBirth: String?, gender: String?) async -> DomainResult<Void>

    /// Direct field write to `users/{uid}/private/profile.recentLocationLabels`
    /// — `UserRepository.updatePrivateProfile`'s write map has no parameter
    /// for this field (see that mapper's doc comment), so Location Settings'
    /// "recent locations" history is maintained here instead.
    func updateRecentLocationLabels(uid: String, labels: [String]) async -> DomainResult<Void>
}
