import FirebaseAuth
import Foundation

/// The one place a raw `FirebaseAuth.User` is read — extracted as top-level
/// functions (not private methods on `FirebaseAuthRepositoryImpl`) so they're
/// directly unit-testable. Mirrors Android's `AuthUserMapper.kt`.

extension User {
    func toAuthUser() -> AuthUser {
        // Matched by raw provider-ID string (not a symbolic SDK constant) —
        // "password"/"google.com"/"apple.com" are Firebase Auth's own stable
        // provider identifiers, mirroring Android's
        // `EmailAuthProvider.PROVIDER_ID`/`GoogleAuthProvider.PROVIDER_ID` match.
        var methods = Set<SignInMethod>()
        for info in providerData {
            switch info.providerID {
            case "password": methods.insert(.email)
            case "google.com": methods.insert(.google)
            case "apple.com": methods.insert(.apple)
            default: break
            }
        }
        return AuthUser(
            uid: uid,
            email: email,
            isEmailVerified: isEmailVerified,
            displayName: displayName,
            photoUrl: photoURL?.absoluteString,
            signInMethods: methods
        )
    }
}

/// Maps the `Auth.addStateDidChangeListener` callback's `currentUser` to an
/// `AuthState` — `.disabled` is never produced here (a cached
/// `FirebaseAuth.User` has no client-visible "disabled" flag; that state is
/// only discoverable via a failed call mapping to `DomainError.userDisabled`,
/// which sign-in call sites handle directly). Mirrors Android's `toAuthState`.
func authStateFrom(_ user: User?) -> AuthState {
    guard let user else { return .signedOut }
    return user.isEmailVerified ? .signedInVerified(user.toAuthUser()) : .signedInUnverified(user.toAuthUser())
}
