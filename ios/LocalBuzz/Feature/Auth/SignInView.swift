import SwiftUI

/// Ported from `feature/auth/SignInScreen.kt`: email, password, "Forgot
/// password?", Sign in, a divider, then Google's (and, the pre-approved
/// addition, Apple's) sign-in button, then a "Create one" link. Errors are
/// shown as an alert in place of Android's `Snackbar` (the closest SwiftUI
/// equivalent for a transient error message; the field layout itself is
/// unchanged). Uses the ported `LocalBuzzTopBar` (not a native
/// `.navigationTitle`) to match Android's `Scaffold(topBar = LocalBuzzTopBar(...))`
/// exactly.
struct SignInView: View {
    @ObservedObject var viewModel: SignInViewModel
    let onNavigateBack: () -> Void
    let onNavigateToResetPassword: () -> Void
    let onNavigateToCreateAccount: () -> Void
    let onSignedIn: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Sign in", onNavigateBack: onNavigateBack)
            ScrollView {
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                    LocalBuzzTextField(
                        value: $viewModel.email,
                        label: "Email",
                        keyboardType: .emailAddress,
                        enabled: !viewModel.isSubmitting
                    )
                    LocalBuzzTextField(
                        value: $viewModel.password,
                        label: "Password",
                        isPassword: true,
                        enabled: !viewModel.isSubmitting
                    )
                    Button("Forgot password?", action: onNavigateToResetPassword)
                        .font(LocalBuzzTextStyles.bodyMedium)

                    PrimaryButton(
                        text: "Sign in",
                        onClick: viewModel.submit,
                        enabled: viewModel.canSubmit,
                        isLoading: viewModel.isSubmitting
                    )

                    Divider()

                    GoogleSignInButton(
                        onStarted: viewModel.googleSignInStarted,
                        onSucceeded: viewModel.googleSignInSucceeded,
                        onCancelled: viewModel.googleSignInCancelled,
                        onUnavailable: viewModel.googleSignInUnavailable,
                        onFailed: viewModel.googleSignInFailed,
                        enabled: !viewModel.isSubmitting && !viewModel.isGoogleSignInInProgress
                    )
                    AppleSignInButton(
                        onStarted: viewModel.appleSignInStarted,
                        onSucceeded: viewModel.appleSignInSucceeded,
                        onCancelled: viewModel.appleSignInCancelled,
                        onFailed: viewModel.appleSignInFailed,
                        enabled: !viewModel.isSubmitting && !viewModel.isAppleSignInInProgress
                    )

                    Button("Don't have an account? Create one", action: onNavigateToCreateAccount)
                        .font(LocalBuzzTextStyles.bodyMedium)
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationBarBackButtonHidden(true)
        .onChange(of: viewModel.didSignIn) { _, didSignIn in
            if didSignIn { onSignedIn() }
        }
        .alert(
            "",
            isPresented: Binding(
                get: { viewModel.errorMessage != nil },
                set: { if !$0 { viewModel.errorMessageShown() } }
            ),
            actions: {},
            message: { Text(viewModel.errorMessage ?? "") }
        )
    }
}
