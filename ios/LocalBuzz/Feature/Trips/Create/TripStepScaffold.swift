import SwiftUI

/// Shared chrome for the create-trip stepper — progress bar, title/subtitle,
/// content, then a Back/Continue button row. Mirrors Android's
/// `TripStepScaffold`. No `LocalBuzzTopBar`/native nav bar — Android's own
/// source has no app bar on this screen either, only this bottom button row.
struct TripStepScaffold<Content: View>: View {
    let step: CreateTripStep
    let title: String
    let subtitle: String
    let onBack: () -> Void
    let onContinue: () -> Void
    let continueEnabled: Bool
    var continueLabel: String = "Continue"
    var isContinueLoading = false
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            let progress = Double(step.rawValue + 1) / Double(CreateTripStep.totalSteps)
            ProgressView(value: progress)
                .accessibilityLabel("Step \(step.rawValue + 1) of \(CreateTripStep.totalSteps)")
                .padding(.top, LocalBuzzDimens.space16)

            Text(title)
                .font(LocalBuzzTextStyles.screenTitle)
                .padding(.top, LocalBuzzDimens.space24)
            Text(subtitle)
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                .padding(.top, LocalBuzzDimens.space8)

            ScrollView {
                content()
            }
            .padding(.top, LocalBuzzDimens.space24)
            .frame(maxHeight: .infinity)

            HStack(spacing: LocalBuzzDimens.space12) {
                if step.rawValue > 0 {
                    SecondaryButton(text: "Back", onClick: onBack)
                }
                PrimaryButton(text: continueLabel, onClick: onContinue, enabled: continueEnabled, isLoading: isContinueLoading)
            }
            .padding(.bottom, LocalBuzzDimens.space16)
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
        .navigationBarHidden(true)
    }
}
