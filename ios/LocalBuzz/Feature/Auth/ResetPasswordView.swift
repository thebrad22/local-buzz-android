import SwiftUI

/// Ported from `feature/auth/ResetPasswordScreen.kt`: a plain form, then a
/// confirmation state ("If an account exists for {email}...") once sent.
struct ResetPasswordView: View {
    @ObservedObject var viewModel: ResetPasswordViewModel
    let onNavigateBack: () -> Void
    let onReturnToSignIn: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Reset password", onNavigateBack: onNavigateBack)
            if viewModel.didSend {
                VStack(spacing: LocalBuzzDimens.space16) {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: LocalBuzzDimens.iconSizeLarge))
                        .foregroundStyle(LocalBuzzColors.primary)
                    Text("If an account exists for \(viewModel.email), a reset link is on its way.")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .multilineTextAlignment(.center)
                    SecondaryButton(text: "Return to sign in", onClick: onReturnToSignIn, fullWidth: false)
                }
                .padding(LocalBuzzDimens.space24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                    Text("Enter your account email and we'll send a reset link.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    LocalBuzzTextField(
                        value: $viewModel.email,
                        label: "Email",
                        keyboardType: .emailAddress,
                        enabled: !viewModel.isSubmitting
                    )
                    PrimaryButton(
                        text: "Send reset link",
                        onClick: viewModel.submit,
                        enabled: viewModel.canSubmit,
                        isLoading: viewModel.isSubmitting
                    )
                    Spacer()
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationBarBackButtonHidden(true)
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
