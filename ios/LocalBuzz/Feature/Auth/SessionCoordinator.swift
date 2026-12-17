import Foundation

/// The single place sign-out logic lives — every "Sign out" action in the
/// app (Account screen, Verify Email's "Change account", Account Status
/// screen) calls this rather than `AuthRepository.signOut()` directly, so
/// the full cleanup sequence never drifts out of sync between call sites.
/// Navigation reset itself is the caller's job (each call site follows this
/// by re-triggering `AppStartResolver`), since this type has no navigation
/// handle to reset. Mirrors Android's `SessionCoordinator` (`core/auth/SessionCoordinator.kt`).
///
/// Android's version additionally clears `OnboardingDraftStore` (a
/// DataStore-backed persisted draft) on sign-out. No iOS equivalent draft
/// store exists yet — Chunk 4's `OnboardingViewModel` keeps its draft
/// in-memory only for the lifetime of the flow (see that type's doc comment)
/// — so there is nothing to clear here today. Flagged as a known
/// simplification in the chunk log; add the clear call here if/when a
/// persisted draft store is built.
struct SessionCoordinator {
    let authRepository: AuthRepository
    /// Chunk 13: removes this install's FCM token (with the pre-sign-out uid,
    /// while Firestore rules still allow it) before signing out — Android's
    /// `RemoveFcmTokenUseCase` step. Optional so existing call sites/tests that
    /// don't pass it keep working.
    var pushTokenService: PushTokenService?

    func signOut() async {
        if let pushTokenService, let uid = authRepository.currentUser()?.uid {
            await pushTokenService.removeToken(uid: uid)
        }
        _ = await authRepository.signOut()
    }
}
