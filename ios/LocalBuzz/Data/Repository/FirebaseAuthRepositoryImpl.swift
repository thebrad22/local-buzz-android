import FirebaseAuth
import Foundation

/// Mirrors Android's `FirebaseAuthRepositoryImpl`, plus Sign in with Apple
/// (the pre-approved iOS-only addition, `IOS_BUILD_PLAN.md` deviation 1).
final class FirebaseAuthRepositoryImpl: AuthRepository {
    private let firebaseAvailability: FirebaseAvailability

    init(firebaseAvailability: FirebaseAvailability) {
        self.firebaseAvailability = firebaseAvailability
    }

    private var auth: Auth { Auth.auth() }

    func observeAuthState() -> AsyncStream<AuthState> {
        AsyncStream { continuation in
            guard firebaseAvailability.isConfigured else {
                continuation.yield(.error(.backendUnavailable))
                continuation.finish()
                return
            }
            continuation.yield(.initializing)
            let handle = auth.addStateDidChangeListener { _, user in
                continuation.yield(authStateFrom(user))
            }
            continuation.onTermination = { _ in
                Auth.auth().removeStateDidChangeListener(handle)
            }
        }
    }

    func registerWithEmail(email: String, password: String) async -> DomainResult<AuthUser> {
        await authCall(firebaseAvailability) {
            let result = try await self.auth.createUser(withEmail: email, password: password)
            return result.user.toAuthUser()
        }
    }

    func signInWithEmail(email: String, password: String) async -> DomainResult<AuthUser> {
        await authCall(firebaseAvailability) {
            let result = try await self.auth.signIn(withEmail: email, password: password)
            return result.user.toAuthUser()
        }
    }

    func signInWithGoogle(idToken: String) async -> DomainResult<AuthUser> {
        await authCall(firebaseAvailability) {
            let credential = GoogleAuthProvider.credential(withIDToken: idToken, accessToken: "")
            let result = try await self.auth.signIn(with: credential)
            return result.user.toAuthUser()
        }
    }

    func signInWithApple(identityToken: String, nonce: String, fullName: String?) async -> DomainResult<AuthUser> {
        await authCall(firebaseAvailability) {
            let credential = OAuthProvider.credential(providerID: .apple, idToken: identityToken, rawNonce: nonce)
            let result = try await self.auth.signIn(with: credential)
            // Apple only ever returns the user's name on the *first*
            // authorization — capture it into the Firebase profile now,
            // since it will be nil on every subsequent sign-in.
            if let fullName, result.user.displayName == nil {
                let changeRequest = result.user.createProfileChangeRequest()
                changeRequest.displayName = fullName
                try? await changeRequest.commitChanges()
            }
            return result.user.toAuthUser()
        }
    }

    func sendEmailVerification() async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let user = auth.currentUser else { return .failure(.notAuthenticated) }
        return await authCall(firebaseAvailability) { try await user.sendEmailVerification() }
    }

    func reloadCurrentUser() async -> DomainResult<AuthUser> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let user = auth.currentUser else { return .failure(.notAuthenticated) }
        return await authCall(firebaseAvailability) {
            try await user.reload()
            return user.toAuthUser()
        }
    }

    func sendPasswordReset(email: String) async -> DomainResult<Void> {
        await authCall(firebaseAvailability) { try await self.auth.sendPasswordReset(withEmail: email) }
    }

    func signOut() async -> DomainResult<Void> {
        await authCall(firebaseAvailability) { try self.auth.signOut() }
    }

    func deleteAccount() async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let user = auth.currentUser else { return .failure(.notAuthenticated) }
        return await authCall(firebaseAvailability) { try await user.delete() }
    }

    func reauthenticateWithEmail(email: String, password: String) async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let user = auth.currentUser else { return .failure(.notAuthenticated) }
        let credential = EmailAuthProvider.credential(withEmail: email, password: password)
        return await authCall(firebaseAvailability) { try await user.reauthenticate(with: credential) }
    }

    func reauthenticateWithGoogle(idToken: String) async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let user = auth.currentUser else { return .failure(.notAuthenticated) }
        let credential = GoogleAuthProvider.credential(withIDToken: idToken, accessToken: "")
        return await authCall(firebaseAvailability) { try await user.reauthenticate(with: credential) }
    }

    func reauthenticateWithApple(identityToken: String, nonce: String) async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard let user = auth.currentUser else { return .failure(.notAuthenticated) }
        let credential = OAuthProvider.credential(providerID: .apple, idToken: identityToken, rawNonce: nonce)
        return await authCall(firebaseAvailability) { try await user.reauthenticate(with: credential) }
    }

    func currentUser() -> AuthUser? {
        guard firebaseAvailability.isConfigured else { return nil }
        return auth.currentUser?.toAuthUser()
    }
}
