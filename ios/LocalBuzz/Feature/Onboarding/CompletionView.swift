import SwiftUI

/// Triggers the actual completion write on first appearing (never before —
/// Review is display-only). Retrying after a failure re-invokes the same
/// idempotent write rather than starting over. Mirrors Android's
/// `CompletionScreen.kt`.
struct CompletionView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onGetStarted: () -> Void

    var body: some View {
        VStack(spacing: LocalBuzzDimens.space16) {
            if let error = viewModel.completionError {
                ErrorState(message: error, onRetry: viewModel.completeOnboarding)
            } else if viewModel.isSaving {
                ProgressView()
                Text("Setting up your account…")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            } else if viewModel.didComplete {
                Circle()
                    .fill(LocalBuzzColors.secondary)
                    .frame(width: 80, height: 80)
                    .overlay(
                        Image(systemName: LocalBuzzIcons.brandMark)
                            .font(.system(size: 32))
                            .foregroundStyle(LocalBuzzColors.onSecondary)
                    )
                Text("You're all set!")
                    .font(LocalBuzzTextStyles.headlineMedium)
                    .multilineTextAlignment(.center)
                Text("Welcome to LocalBuzz" + (viewModel.locationSelection.map { ", \($0.label)" } ?? "") + ".")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .multilineTextAlignment(.center)
                if !viewModel.selectedInterestIds.isEmpty {
                    let topInterests = InterestCategory.allCases
                        .filter { viewModel.selectedInterestIds.contains($0.rawValue) }
                        .prefix(3)
                        .map { $0.displayName }
                        .joined(separator: ", ")
                    Text("Top interests: \(topInterests)")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        .multilineTextAlignment(.center)
                }
                Spacer().frame(height: LocalBuzzDimens.space16)
                PrimaryButton(text: "Start exploring", onClick: onGetStarted, fullWidth: false)
            }
        }
        .padding(LocalBuzzDimens.space24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .onAppear {
            if !viewModel.isSaving, !viewModel.didComplete, viewModel.completionError == nil {
                viewModel.completeOnboarding()
            }
        }
    }
}
