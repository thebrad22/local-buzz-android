import Foundation

/// The real, Firebase-driven resolver for where `RootView` should route.
/// Mirrors Android's `AuthAppStartStateRepository`: composes
/// `AuthRepository.observeAuthState()` with `UserRepository.observeUserAccount(uid:)`
/// (only while signed in and verified) into one `AppStartDestination` — see
/// that Kotlin type's doc comment for the full routing table this replicates
/// exactly.
///
/// Every top-level transition in this app — cold start, sign-in success,
/// registration success, "I have verified" confirmation, onboarding
/// completion, sign-out — routes by asking `RootView` to show `SplashView`
/// again and letting *this* resolution run again, rather than each screen
/// re-deriving "where do I go next" itself. That keeps the routing table in
/// exactly one place, exactly like the Android source.
///
/// Because both underlying streams are live, an account that gets
/// suspended/disabled by an admin while the app is already sitting on
/// Splash-resolved content re-resolves on the next emission — same
/// documented, proportionate scope boundary Android's version accepted
/// (`AuthAppStartStateRepository`'s doc comment) rather than a continuously
/// active global router.
@MainActor
final class AppStartResolver: ObservableObject {
    enum State: Equatable {
        case loading
        case resolved(AppStartDestination)
    }

    @Published private(set) var state: State = .loading

    private let authRepository: AuthRepository
    private let userRepository: UserRepository
    private var resolutionTask: Task<Void, Never>?

    init(authRepository: AuthRepository, userRepository: UserRepository) {
        self.authRepository = authRepository
        self.userRepository = userRepository
    }

    /// Idempotent — safe to call multiple times (e.g. `RootView.onAppear`
    /// firing more than once); only the first call actually starts the
    /// observation loop, mirroring Android's `started` guard.
    func start() {
        guard resolutionTask == nil else { return }
        resolutionTask = Task { [weak self] in
            guard let self else { return }
            for await authState in self.authRepository.observeAuthState() {
                await self.resolve(from: authState)
            }
        }
    }

    private var accountObservationTask: Task<Void, Never>?

    private func resolve(from authState: AuthState) async {
        accountObservationTask?.cancel()
        switch authState {
        case .initializing:
            state = .loading
        case .signedOut:
            state = .resolved(.authentication)
        case .signedInUnverified:
            state = .resolved(.verifyEmail)
        case let .disabled:
            state = .resolved(.accountStatus)
        case .error:
            // Fail open to Authentication rather than hang on Loading
            // forever — the user can always retry sign-in, and an
            // indefinite spinner is worse than a safe default.
            state = .resolved(.authentication)
        case let .signedInVerified(user):
            accountObservationTask = Task { [weak self] in
                guard let self else { return }
                for await result in self.userRepository.observeUserAccount(uid: user.uid) {
                    if Task.isCancelled { return }
                    await MainActor.run {
                        self.state = .resolved(Self.destination(for: result))
                    }
                }
            }
        }
    }

    private static func destination(for result: DomainResult<UserAccount>) -> AppStartDestination {
        switch result {
        case let .success(account):
            return destination(for: account)
        case .failure:
            // The account doc may not exist yet for a brief window right
            // after registration, before provisioning completes —
            // Onboarding is the safe default either way (a real account
            // with onboardingComplete = true never routes here again once
            // the doc exists and is read successfully).
            return .onboarding
        }
    }

    private static func destination(for account: UserAccount) -> AppStartDestination {
        switch account.accountStatus {
        case .suspended, .disabled:
            return .accountStatus
        case .deletionPending:
            return .deletionPending
        case .deleted, .unknown, .active:
            return account.onboardingComplete ? .main : .onboarding
        }
    }
}
