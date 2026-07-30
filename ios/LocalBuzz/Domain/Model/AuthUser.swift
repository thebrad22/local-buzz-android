import Foundation

/// How the current session was established — drives Reauthenticate UI (email
/// vs Google/Apple) and analytics, never used for authorization decisions.
/// Mirrors Android's `SignInMethod`. `.apple` is the one pre-approved
/// iOS-only addition (`IOS_BUILD_PLAN.md`'s parity requirement, deviation 1).
enum SignInMethod {
    case email
    case google
    case apple
    case unknown
}

/// Firebase-agnostic view of the signed-in Firebase user — `FirebaseAuth.User`
/// itself never leaves `Data/Repository` (see `AUTH_SETUP.md` /
/// `FirebaseAuthRepositoryImpl`). Feature code depends only on this type.
/// Mirrors Android's `AuthUser`.
struct AuthUser: Equatable {
    let uid: String
    let email: String?
    let isEmailVerified: Bool
    let displayName: String?
    let photoUrl: String?
    let signInMethods: Set<SignInMethod>

    static func == (lhs: AuthUser, rhs: AuthUser) -> Bool {
        lhs.uid == rhs.uid && lhs.email == rhs.email && lhs.isEmailVerified == rhs.isEmailVerified
            && lhs.displayName == rhs.displayName && lhs.photoUrl == rhs.photoUrl
            && lhs.signInMethods == rhs.signInMethods
    }
}

extension SignInMethod: Equatable, Hashable {}
