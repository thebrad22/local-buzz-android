import SwiftUI

/// Ported from `feature/onboarding/SearchRadiusScreen.kt`.
struct SearchRadiusView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void

    private static let quickOptionsMiles = [5, 10, 25, 50]

    var body: some View {
        OnboardingStepScaffold(
            step: .searchRadius,
            title: "How far should we look?",
            subtitle: viewModel.isLocationDeferred
                ? "This applies once you set a location — you can do that anytime from Account settings."
                : "You can change this anytime from Account settings.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue
        ) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                HStack {
                    ForEach(Self.quickOptionsMiles, id: \.self) { miles in
                        FilterChip(
                            label: "\(miles) mi",
                            isSelected: viewModel.searchRadiusMiles == miles,
                            onTap: { viewModel.searchRadiusMiles = miles }
                        )
                    }
                }
                Text("\(viewModel.searchRadiusMiles) miles").font(LocalBuzzTextStyles.titleMedium)
                Slider(
                    value: Binding(
                        get: { Double(viewModel.searchRadiusMiles) },
                        set: { viewModel.searchRadiusMiles = Int($0) }
                    ),
                    in: Double(PrivateProfile.minSearchRadiusMiles)...Double(PrivateProfile.maxSearchRadiusMiles)
                )
                .accessibilityLabel("Search radius, \(viewModel.searchRadiusMiles) miles")
            }
        }
    }
}

/// A minimal filter-chip control shared by the Search Radius and Interests
/// steps — a lighter-weight local equivalent of Android's Material 3
/// `FilterChip` used only within onboarding until Chunk 2's design-system
/// `FilterChipRow` (built for Explore/Home's filter rows) is confirmed to fit
/// this exact single-chip toggle use case.
struct FilterChip: View {
    let label: String
    let isSelected: Bool
    let onTap: () -> Void
    var icon: String?

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: LocalBuzzDimens.space4) {
                if let icon { Image(systemName: icon) }
                Text(label).font(LocalBuzzTextStyles.labelLarge)
            }
            .padding(.horizontal, LocalBuzzDimens.space12)
            .padding(.vertical, LocalBuzzDimens.space8)
            .background(isSelected ? LocalBuzzColors.primaryContainer : LocalBuzzColors.surfaceVariant)
            .foregroundStyle(isSelected ? LocalBuzzColors.onPrimaryContainer : LocalBuzzColors.onSurfaceVariant)
            .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}
