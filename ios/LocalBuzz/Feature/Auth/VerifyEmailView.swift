import SwiftUI
import UIKit

/// Ported from `feature/auth/VerifyEmailScreen.kt`.
struct VerifyEmailView: View {
    @ObservedObject var viewModel: VerifyEmailViewModel
    let onVerified: () -> Void
    let onSignedOut: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Verify your email")
            verifyEmailContent
        }
        .navigationBarBackButtonHidden(true)
        .onChange(of: viewModel.isVerified) { _, isVerified in
            if isVerified { onVerified() }
        }
        .onChange(of: viewModel.didSignOut) { _, didSignOut in
            if didSignOut { onSignedOut() }
        }
    }

    private var verifyEmailContent: some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            Image(systemName: "envelope.fill")
                .font(.system(size: LocalBuzzDimens.iconSizeLarge))
                .foregroundStyle(LocalBuzzColors.primary)
            Text("Check your inbox")
                .font(LocalBuzzTextStyles.titleMedium)
                .multilineTextAlignment(.center)
            Text("We sent a verification link to \(viewModel.email ?? "your email address"). Tap the link, then come back and tap \"I have verified.\"")
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                .multilineTextAlignment(.center)
            if let infoMessage = viewModel.infoMessage {
                Text(infoMessage).font(LocalBuzzTextStyles.bodyMedium).multilineTextAlignment(.center)
            }
            if let errorMessage = viewModel.errorMessage {
                Text(errorMessage)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.error)
                    .multilineTextAlignment(.center)
            }
            PrimaryButton(text: "I have verified", onClick: viewModel.checkVerification, isLoading: viewModel.isCheckingVerification, fullWidth: false)
            SecondaryButton(
                text: "Open email app",
                onClick: {
                    if let url = URL(string: "message://") {
                        UIApplication.shared.open(url)
                    }
                },
                fullWidth: false
            )
            SecondaryButton(
                text: viewModel.resendCooldownSeconds > 0 ? "Resend in \(viewModel.resendCooldownSeconds)s" : "Resend verification email",
                onClick: viewModel.resend,
                enabled: viewModel.canResend,
                fullWidth: false
            )
            Spacer().frame(height: LocalBuzzDimens.space8)
            SecondaryButton(text: "Sign out and use a different account", onClick: viewModel.signOut, fullWidth: false)
        }
        .padding(LocalBuzzDimens.space24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
