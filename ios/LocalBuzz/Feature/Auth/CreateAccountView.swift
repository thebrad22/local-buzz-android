import SwiftUI

/// Ported from `feature/auth/CreateAccountScreen.kt`. No Apple Sign-In button
/// here — the pre-approved addition is placed only on Welcome/Sign In per
/// `IOS_CHUNK_STEPS.md` Chunk 4 step 4, matching Android's own
/// `CreateAccountScreen` (Google-only) as closely as the one deviation
/// allows. Uses the ported `LocalBuzzTopBar` to match Android's `Scaffold`.
struct CreateAccountView: View {
    @ObservedObject var viewModel: CreateAccountViewModel
    let onNavigateBack: () -> Void
    let onNavigateToSignIn: () -> Void
    let onRegistered: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Create account", onNavigateBack: onNavigateBack)
            ScrollView {
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                    LocalBuzzTextField(
                        value: $viewModel.displayName,
                        label: "Display name",
                        enabled: !viewModel.isSubmitting
                    )
                    LocalBuzzTextField(
                        value: $viewModel.email,
                        label: "Email",
                        keyboardType: .emailAddress,
                        enabled: !viewModel.isSubmitting
                    )
                    LocalBuzzTextField(
                        value: $viewModel.password,
                        label: "Password",
                        supportingText: "At least \(AuthValidation.minPasswordLength) characters",
                        isPassword: true,
                        enabled: !viewModel.isSubmitting
                    )
                    LocalBuzzTextField(
                        value: $viewModel.confirmPassword,
                        label: "Confirm password",
                        errorText: viewModel.passwordsMatch ? nil : "Passwords don't match",
                        isPassword: true,
                        enabled: !viewModel.isSubmitting
                    )
                    PrimaryButton(
                        text: "Create account",
                        onClick: viewModel.submit,
                        enabled: viewModel.canSubmit && viewModel.passwordsMatch,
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

                    Button("Already have an account? Sign in", action: onNavigateToSignIn)
                        .font(LocalBuzzTextStyles.bodyMedium)
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationBarBackButtonHidden(true)
        .onChange(of: viewModel.didRegister) { _, didRegister in
            if didRegister { onRegistered() }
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
