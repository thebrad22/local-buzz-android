import Foundation

/// Keeps RevenueCat's App User ID in lockstep with Firebase Auth so
/// entitlement state never leaks between users. Firebase UID is always the
/// App User ID (email never is). Mirrors Android's `RevenueCatIdentityCoordinator`.
final class RevenueCatIdentityCoordinator {
    private let client: RevenueCatClient
    private let authRepository: AuthRepository
    private let publicApiKey: String
    private let lock = NSLock()
    private var started = false
    private var currentUid: String?
    private var task: Task<Void, Never>?

    init(client: RevenueCatClient, authRepository: AuthRepository, publicApiKey: String) {
        self.client = client
        self.authRepository = authRepository
        self.publicApiKey = publicApiKey
    }

    deinit { task?.cancel() }

    /// Idempotent.
    func start() {
        let shouldStart = lock.withLock { () -> Bool in
            if started { return false }
            started = true
            return true
        }
        guard shouldStart else { return }
        task = Task { [weak self] in
            guard let self else { return }
            var last: String??
            for await state in self.authRepository.observeAuthState() {
                let uid = Self.uid(of: state)
                if let last, last == uid { continue }
                last = .some(uid)
                await self.onAuthStateChanged(uid: uid)
            }
        }
    }

    private func onAuthStateChanged(uid: String?) async {
        // Missing key is surfaced as `.notConfigured` by the repository.
        guard !publicApiKey.isEmpty else { return }
        let previous = lock.withLock { currentUid }
        switch (uid, client.isConfigured) {
        case (nil, _):
            if client.isConfigured, previous != nil { _ = await client.logOut() }
            lock.withLock { currentUid = nil }
        case let (uid?, false):
            client.configure(publicApiKey: publicApiKey, appUserId: uid)
            lock.withLock { currentUid = uid }
        case let (uid?, true):
            if uid != previous {
                // Account switch without a sign-out: swap the whole identity.
                _ = await client.logIn(appUserId: uid)
                lock.withLock { currentUid = uid }
            }
        }
    }

    private static func uid(of state: AuthState) -> String? {
        switch state {
        case let .signedInUnverified(user), let .signedInVerified(user): return user.uid
        default: return nil
        }
    }
}
