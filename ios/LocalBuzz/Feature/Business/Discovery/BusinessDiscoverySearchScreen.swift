import SwiftUI

/// Setup screen — category/radius filters inline (no separate Filters
/// screen: businesses only have two filter dimensions). Destination is
/// read-only, seeded from wherever this flow was entered. Mirrors Android's
/// `BusinessDiscoverySearchScreen`.
struct BusinessDiscoverySearchScreen: View {
    @ObservedObject var viewModel: BusinessDiscoveryViewModel
    let onNavigateBack: () -> Void
    let onSearchStarted: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        VStack(spacing: 0) {
            LocalBuzzTopBar(title: "Discover Businesses", onNavigateBack: onNavigateBack)
            ScrollView {
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                    destinationSummaryCard(uiState)
                    categorySection(uiState)
                    radiusSection(uiState)
                    quotaSection(uiState)
                    if uiState.backendAvailable == false {
                        Text(uiState.resultMessage ?? "External business search isn't set up yet.")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.error)
                    }
                    PrimaryButton(
                        text: uiState.quota?.remaining == 0 ? "Daily search limit reached" : "Search the web",
                        onClick: {
                            viewModel.onAction(.search)
                            onSearchStarted()
                        },
                        enabled: uiState.canSearch && !uiState.isSearching,
                        isLoading: uiState.isSearching
                    )
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationBarHidden(true)
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func destinationSummaryCard(_ uiState: BusinessDiscoveryUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(uiState.destinationLabel.isEmpty ? "Current area" : uiState.destinationLabel).font(LocalBuzzTextStyles.titleMedium)
            Text("Searches the web for local businesses not yet on LocalBuzz, near this area.")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surfaceVariant.opacity(0.4))
        .clipShape(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium))
    }

    private func categorySection(_ uiState: BusinessDiscoveryUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Categories").font(LocalBuzzTextStyles.titleSmall)
            FilterChipRow(
                options: DiscoveryBusinessCategories.all.map { FilterChipOption(id: $0, label: BusinessDiscoveryDisplay.categoryDisplayName($0)) },
                selectedIds: uiState.selectedCategories,
                onToggle: { option in viewModel.onAction(.toggleCategory(option.id)) }
            )
            .padding(.horizontal, -LocalBuzzDimens.space16)
        }
    }

    private func radiusSection(_ uiState: BusinessDiscoveryUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Search radius").font(LocalBuzzTextStyles.titleSmall)
            FilterChipRow(
                options: BusinessDiscoveryDisplay.radiusOptionsMiles.map { FilterChipOption(id: String($0), label: "\(Int($0)) mi") },
                selectedIds: [String(uiState.radiusMiles)],
                onToggle: { option in
                    if let value = Double(option.id) { viewModel.onAction(.setRadiusMiles(value)) }
                }
            )
            .padding(.horizontal, -LocalBuzzDimens.space16)
        }
    }

    @ViewBuilder
    private func quotaSection(_ uiState: BusinessDiscoveryUiState) -> some View {
        if let quota = uiState.quota {
            Text("Searches today: \(quota.used)/\(quota.limit) (\(quota.remaining) remaining)")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
        }
    }
}
