import SwiftUI

/// The app's real top-level switcher — replaces Chunk 1's direct
/// `MainTabView()` root. Mirrors Android's Splash-always-resolves-first
/// model (`APP_SPEC.md` §3.2: "Splash always resolves to either
/// Authentication... or Main..."): every top-level transition (sign-in,
/// registration, verification, onboarding completion, sign-out) routes back
/// through `AppStartResolver` rather than each screen choosing the next
/// screen itself, keeping the routing table in exactly one place.
struct RootView: View {
    @StateObject private var dependencies: AppDependencies
    @StateObject private var resolver: AppStartResolver

    init() {
        let dependencies = AppDependencies()
        _dependencies = StateObject(wrappedValue: dependencies)
        _resolver = StateObject(
            wrappedValue: AppStartResolver(
                authRepository: dependencies.authRepository,
                userRepository: dependencies.userRepository
            )
        )
    }

    var body: some View {
        Group {
            switch resolver.state {
            case .loading:
                SplashView()
            case let .resolved(destination):
                resolvedView(for: destination)
            }
        }
        .environmentObject(dependencies)
        .onAppear {
            resolver.start()
            PushBridge.shared.attach(tokenService: dependencies.pushTokenService, router: dependencies.notificationRouter)
        }
        .onOpenURL { url in dependencies.deepLinkCoordinator.handle(url) }
    }

    @ViewBuilder
    private func resolvedView(for destination: AppStartDestination) -> some View {
        switch destination {
        case .authentication:
            AuthFlowView(
                dependencies: dependencies,
                onResolved: { resolver.start() }
            )
        case .verifyEmail:
            NavigationStack {
                VerifyEmailView(
                    viewModel: VerifyEmailViewModel(
                        authRepository: dependencies.authRepository,
                        sessionCoordinator: SessionCoordinator(authRepository: dependencies.authRepository, pushTokenService: dependencies.pushTokenService)
                    ),
                    onVerified: { resolver.start() },
                    onSignedOut: { resolver.start() }
                )
            }
        case .onboarding:
            OnboardingFlowView(dependencies: dependencies, onCompleted: { resolver.start() })
        case .main:
            MainTabView(onSignedOut: { resolver.start() })
        case .accountStatus, .deletionPending:
            NavigationStack {
                AccountStatusView(
                    viewModel: AccountStatusViewModel(
                        authRepository: dependencies.authRepository,
                        userRepository: dependencies.userRepository,
                        sessionCoordinator: SessionCoordinator(authRepository: dependencies.authRepository, pushTokenService: dependencies.pushTokenService)
                    ),
                    onSignedOut: { resolver.start() }
                )
            }
        }
    }
}

#Preview {
    RootView()
}
