import SwiftUI

/// Routes: Welcome -> {CreateAccount, SignIn}; SignIn -> {ResetPassword,
/// CreateAccount}; CreateAccount -> {SignIn}. Mirrors Android's `authGraph`
/// (`feature/auth/AuthNavigation.kt`) using a `NavigationStack` + `NavigationPath`
/// in place of Navigation Compose's typed routes. Every terminal success
/// (sign-in, registration) calls `onResolved`, which asks `RootView` to
/// re-run `AppStartResolver` rather than choosing the next destination
/// itself — same "always bounce back through Splash" rule the Android source
/// documents on `AuthAppStartStateRepository`.
private enum AuthRoute: Hashable {
    case signIn
    case createAccount
    case resetPassword
    case terms
    case privacy
}

struct AuthFlowView: View {
    let dependencies: AppDependencies
    let onResolved: () -> Void

    @State private var path = NavigationPath()

    var body: some View {
        NavigationStack(path: $path) {
            WelcomeView(
                onCreateAccount: { path.append(AuthRoute.createAccount) },
                onSignIn: { path.append(AuthRoute.signIn) },
                onOpenTerms: { path.append(AuthRoute.terms) },
                onOpenPrivacy: { path.append(AuthRoute.privacy) }
            )
            .navigationDestination(for: AuthRoute.self) { route in
                switch route {
                case .signIn:
                    SignInView(
                        viewModel: SignInViewModel(authRepository: dependencies.authRepository, userRepository: dependencies.userRepository),
                        onNavigateBack: { path.removeLast() },
                        onNavigateToResetPassword: { path.append(AuthRoute.resetPassword) },
                        onNavigateToCreateAccount: { path.append(AuthRoute.createAccount) },
                        onSignedIn: onResolved
                    )
                case .createAccount:
                    CreateAccountView(
                        viewModel: CreateAccountViewModel(authRepository: dependencies.authRepository, userRepository: dependencies.userRepository),
                        onNavigateBack: { path.removeLast() },
                        onNavigateToSignIn: { path.append(AuthRoute.signIn) },
                        onRegistered: onResolved
                    )
                case .resetPassword:
                    ResetPasswordView(
                        viewModel: ResetPasswordViewModel(authRepository: dependencies.authRepository),
                        onNavigateBack: { path.removeLast() },
                        onReturnToSignIn: { path.removeLast() }
                    )
                case .terms:
                    AuthPlaceholderView(
                        title: "Terms of Service",
                        message: "The full LocalBuzz Terms of Service will be added in a later chunk."
                    )
                case .privacy:
                    AuthPlaceholderView(
                        title: "Privacy Policy",
                        message: "The full LocalBuzz Privacy Policy will be added in a later chunk."
                    )
                }
            }
        }
    }
}
