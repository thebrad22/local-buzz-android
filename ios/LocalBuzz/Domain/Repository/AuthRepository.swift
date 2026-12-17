import Foundation

/// The only place Firebase Auth is touched outside `Data/Repository` —
/// feature code depends on this and never on `FirebaseAuth`/`FirebaseAuth.User`
/// directly (`AUTH_SETUP.md`). Every method returns a typed `DomainResult`
/// instead of throwing. Mirrors Android's `AuthRepository`.
protocol AuthRepository {
    /// Emits `.initializing` once at collection start, then mirrors Firebase
    /// Auth's own `AuthStateDidChangeListener` — see `AuthState`'s doc
    /// comment for the full state list.
    func observeAuthState() -> AsyncStream<AuthState>

    func registerWithEmail(email: String, password: String) async -> DomainResult<AuthUser>
    func signInWithEmail(email: String, password: String) async -> DomainResult<AuthUser>

    /// `googleIdToken` is the ID token string already extracted from a
    /// Google Sign-In iOS SDK credential — the SDK's own types never reach
    /// this interface (extraction happens at the ViewModel/
    /// `GoogleSignInController` boundary, mirroring "no raw FirebaseAuth.User
    /// outside the data layer" applied to the credential type too).
    func signInWithGoogle(idToken: String) async -> DomainResult<AuthUser>

    /// `identityToken`/`nonce` come from a `ASAuthorizationAppleIDCredential`
    /// — the pre-approved iOS-only addition (`IOS_BUILD_PLAN.md`'s parity
    /// requirement, deviation 1). Android has no equivalent method.
    func signInWithApple(identityToken: String, nonce: String, fullName: String?) async -> DomainResult<AuthUser>

    func sendEmailVerification() async -> DomainResult<Void>

    /// Reloads the Firebase user from the server — the only way
    /// `isEmailVerified` is ever trusted (never inferred from having sent a
    /// verification email).
    func reloadCurrentUser() async -> DomainResult<AuthUser>

    func sendPasswordReset(email: String) async -> DomainResult<Void>
    func signOut() async -> DomainResult<Void>

    /// Deletes only the Firebase Auth account — application-data cleanup is a
    /// separate, not-yet-built backend workflow (`accountDeletionRequests`,
    /// see `APP_SPEC.md` §4.6); never call this as a stand-in for full
    /// account deletion.
    func deleteAccount() async -> DomainResult<Void>

    func reauthenticateWithEmail(email: String, password: String) async -> DomainResult<Void>
    func reauthenticateWithGoogle(idToken: String) async -> DomainResult<Void>
    /// iOS-only addition (Apple sign-in has no Android counterpart): Apple
    /// users must be able to re-authenticate for account deletion.
    func reauthenticateWithApple(identityToken: String, nonce: String) async -> DomainResult<Void>

    /// Synchronous, non-suspending snapshot of the current session — for
    /// call sites that just need a uid and don't want to await a stream.
    func currentUser() -> AuthUser?
}

extension AuthRepository {
    /// Default so existing conformers/test doubles keep compiling.
    func reauthenticateWithApple(identityToken: String, nonce: String) async -> DomainResult<Void> {
        .failure(.backendUnavailable)
    }
}
