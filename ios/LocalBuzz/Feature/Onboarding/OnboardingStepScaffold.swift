import SwiftUI

/// Shared chrome for every onboarding step view: a progress indicator, a
/// title/subtitle, the step's own content, and a Back/Continue (or Skip)
/// row. Mirrors Android's `OnboardingStepScaffold` (`feature/onboarding/OnboardingStepScaffold.kt`).
struct OnboardingStepScaffold<Content: View>: View {
    let step: OnboardingStep
    let title: String
    let subtitle: String
    let onBack: () -> Void
    let onContinue: () -> Void
    let continueEnabled: Bool
    var continueLabel: String = "Continue"
    let content: Content

    init(
        step: OnboardingStep,
        title: String,
        subtitle: String,
        onBack: @escaping () -> Void,
        onContinue: @escaping () -> Void,
        continueEnabled: Bool,
        continueLabel: String = "Continue",
        @ViewBuilder content: () -> Content
    ) {
        self.step = step
        self.title = title
        self.subtitle = subtitle
        self.onBack = onBack
        self.onContinue = onContinue
        self.continueEnabled = continueEnabled
        self.continueLabel = continueLabel
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ProgressView(value: Double(step.rawValue + 1), total: Double(OnboardingStep.totalSteps))
                .accessibilityLabel("Step \(step.rawValue + 1) of \(OnboardingStep.totalSteps)")
            Spacer().frame(height: LocalBuzzDimens.space24)
            Text(title).font(LocalBuzzTextStyles.headlineMedium)
            Spacer().frame(height: LocalBuzzDimens.space8)
            Text(subtitle)
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Spacer().frame(height: LocalBuzzDimens.space24)

            ScrollView {
                content
            }

            Spacer(minLength: LocalBuzzDimens.space16)

            HStack(spacing: LocalBuzzDimens.space12) {
                if step.rawValue > 0 {
                    SecondaryButton(text: "Back", onClick: onBack)
                }
                PrimaryButton(
                    text: !continueEnabled && step.isSkippable ? "Skip" : continueLabel,
                    onClick: onContinue,
                    enabled: continueEnabled || step.isSkippable
                )
            }
        }
        .padding(LocalBuzzDimens.space16)
    }
}
