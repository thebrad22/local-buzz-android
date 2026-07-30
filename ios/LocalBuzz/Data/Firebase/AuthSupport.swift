import Foundation

/// The Auth counterpart to `firestoreCall`: bails out to
/// `DomainError.backendUnavailable` before touching `Auth.auth()` if
/// Firebase isn't configured, then runs the call with errors mapped via
/// `FirebaseErrorMapper`. Mirrors Android's `authCall`.
func authCall<T: Sendable>(
    _ firebaseAvailability: FirebaseAvailability,
    _ block: () async throws -> T
) async -> DomainResult<T> {
    guard firebaseAvailability.isConfigured else {
        return .failure(.backendUnavailable)
    }
    return await runCatchingAuth(block)
}
