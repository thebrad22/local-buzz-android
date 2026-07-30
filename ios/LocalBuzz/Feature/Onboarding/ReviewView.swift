import SwiftUI

/// Ported from `feature/onboarding/ReviewScreen.kt`: a read-only summary of
/// every step with per-row "Edit" links back into that step.
struct ReviewView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void
    let onEditStep: (OnboardingStep) -> Void

    var body: some View {
        OnboardingStepScaffold(
            step: .review,
            title: "Review your profile",
            subtitle: "Everything looks good? You can always change these later in Account settings.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue,
            continueLabel: "Looks good"
        ) {
            VStack(spacing: 0) {
                row("Name", viewModel.displayName.isEmpty ? "Not set" : viewModel.displayName) { onEditStep(.namePhoto) }
                Divider()
                row("Location", viewModel.locationSelection?.label ?? "Not set") { onEditStep(.location) }
                Divider()
                row("Search radius", "\(viewModel.searchRadiusMiles) miles") { onEditStep(.searchRadius) }
                Divider()
                row(
                    "Interests",
                    InterestCategory.allCases
                        .filter { viewModel.selectedInterestIds.contains($0.rawValue) }
                        .map { $0.displayName }
                        .joined(separator: ", ")
                        .isEmpty ? "None selected" : InterestCategory.allCases
                        .filter { viewModel.selectedInterestIds.contains($0.rawValue) }
                        .map { $0.displayName }
                        .joined(separator: ", ")
                ) { onEditStep(.interests) }
                Divider()
                row(
                    "Optional details",
                    [viewModel.dateOfBirth.isEmpty ? nil : "DOB set", viewModel.gender?.displayName]
                        .compactMap { $0 }.joined(separator: ", ").isEmpty
                        ? "Not provided"
                        : [viewModel.dateOfBirth.isEmpty ? nil : "DOB set", viewModel.gender?.displayName]
                            .compactMap { $0 }.joined(separator: ", ")
                ) { onEditStep(.optionalDetails) }
                Divider()
                row(
                    "Notifications",
                    viewModel.notificationPermissionState == .granted ? "Enabled" : "Not enabled"
                ) { onEditStep(.notifications) }
            }
        }
    }

    private func row(_ label: String, _ value: String, onEdit: @escaping () -> Void) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(label).font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                Text(value).font(LocalBuzzTextStyles.bodyLarge)
            }
            Spacer()
            Button("Edit", action: onEdit)
        }
        .padding(.vertical, LocalBuzzDimens.space8)
    }
}
