import SwiftUI
import UIKit

/// Ported from `feature/auth/AccountStatusScreen.kt`. Serves both suspended/
/// disabled accounts and the deletion-pending state (same screen on Android
/// too — see that Kotlin file's doc comment on `accountStatusScreens`).
struct AccountStatusView: View {
    @ObservedObject var viewModel: AccountStatusViewModel
    let onSignedOut: () -> Void

    private static let supportEmail = "support@localbuzz.app"

    private struct StatusCopy {
        let systemImage: String
        let title: String
        let explanation: String
    }

    private func copy(for status: AccountStatus) -> StatusCopy {
        switch status {
        case .suspended:
            return StatusCopy(
                systemImage: "nosign",
                title: "Your account is suspended",
                explanation: "Your account has been temporarily suspended for a violation of our community guidelines. Contact support if you think this is a mistake."
            )
        case .disabled:
            return StatusCopy(
                systemImage: "person.crop.circle.badge.xmark",
                title: "Your account is disabled",
                explanation: "Your account has been disabled. Contact support for more information."
            )
        case .deletionPending:
            return StatusCopy(
                systemImage: "hourglass",
                title: "Account deletion in progress",
                explanation: "We're processing your request to delete this account and its data. This can take a few days. Contact support if you'd like to cancel this request."
            )
        case .active, .deleted, .unknown:
            return StatusCopy(
                systemImage: "nosign",
                title: "Your account needs attention",
                explanation: "Something about your account needs attention. Contact support for help."
            )
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Account status")
            statusContent
        }
        .navigationBarBackButtonHidden(true)
        .onChange(of: viewModel.didSignOut) { _, didSignOut in
            if didSignOut { onSignedOut() }
        }
    }

    private var statusContent: some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            if viewModel.isLoading {
                ProgressView()
            } else {
                let statusCopy = copy(for: viewModel.status)
                Image(systemName: statusCopy.systemImage)
                    .font(.system(size: LocalBuzzDimens.iconSizeLarge))
                    .foregroundStyle(LocalBuzzColors.error)
                Text(statusCopy.title)
                    .font(LocalBuzzTextStyles.titleMedium)
                    .multilineTextAlignment(.center)
                Text(statusCopy.explanation)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .multilineTextAlignment(.center)
                SecondaryButton(
                    text: "Contact support",
                    onClick: {
                        if let url = URL(string: "mailto:\(Self.supportEmail)") {
                            UIApplication.shared.open(url)
                        }
                    },
                    fullWidth: false
                )
                SecondaryButton(text: "Sign out", onClick: viewModel.signOut, fullWidth: false)
            }
        }
        .padding(LocalBuzzDimens.space24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
