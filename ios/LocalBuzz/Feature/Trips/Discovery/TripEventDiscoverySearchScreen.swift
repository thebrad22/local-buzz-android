import SwiftUI

struct TripEventDiscoverySearchScreen: View {
    @ObservedObject var viewModel: TripEventDiscoveryViewModel
    let onNavigateBack: () -> Void
    let onOpenFilters: () -> Void
    let onSearchStarted: () -> Void

    private static let dateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d, yyyy"
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoadingTrip {
                LoadingScreen(message: "Loading trip details…")
            } else if uiState.tripNotFound {
                ErrorState(message: "We couldn't load this trip.", onRetry: { viewModel.onAction(.retryLoadTrip) })
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                        tripSummaryCard(uiState)
                        categorySection(uiState)
                        togglesSection(uiState)
                        radiusSection(uiState)
                        quotaSection(uiState)
                        if uiState.backendAvailable == false {
                            Text(uiState.resultMessage ?? "External event search isn't set up yet.")
                                .font(LocalBuzzTextStyles.bodySmall)
                                .foregroundStyle(LocalBuzzColors.error)
                        }
                        PrimaryButton(
                            text: uiState.quota?.remaining == 0 ? "Daily search limit reached" : "Search",
                            onClick: {
                                viewModel.onAction(.search)
                                onSearchStarted()
                            },
                            enabled: uiState.canSearch && !uiState.isSearching,
                            isLoading: uiState.isSearching
                        )
                        Button("More filters", action: onOpenFilters)
                            .frame(maxWidth: .infinity)
                    }
                    .padding(LocalBuzzDimens.space16)
                }
            }
        }
        .navigationTitle("Find Events")
        .alert(
            "", isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(uiState.transientMessage ?? "")
        }
    }

    private func tripSummaryCard(_ uiState: TripEventDiscoveryUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(uiState.destinationLabel.isEmpty ? "Destination not set" : uiState.destinationLabel).font(LocalBuzzTextStyles.titleMedium)
            if let start = uiState.startDate, let end = uiState.endDate {
                Text("\(Self.dateFormatter.string(from: start.asUTCDate)) – \(Self.dateFormatter.string(from: end.asUTCDate))")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            } else {
                Text("Trip dates not set").font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            if let timezone = uiState.destinationTimezone {
                Text("Timezone: \(timezone)").font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            if uiState.destinationGeo == nil || uiState.startDate == nil || uiState.endDate == nil {
                Text("Set a destination and dates on this trip before searching for events.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.error)
            } else {
                Text("Searches within this trip's own destination and dates.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
    }

    private func categorySection(_ uiState: TripEventDiscoveryUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Categories").font(LocalBuzzTextStyles.titleSmall)
            FilterChipRow(
                options: discoverySelectableCategories.map { FilterChipOption(id: $0.rawValue, label: $0.discoveryDisplayName) },
                selectedIds: Set(uiState.selectedCategories.map { $0.rawValue }),
                onToggle: { option in
                    if let category = discoverySelectableCategories.first(where: { $0.rawValue == option.id }) {
                        viewModel.onAction(.toggleCategory(category))
                    }
                }
            )
        }
    }

    private func togglesSection(_ uiState: TripEventDiscoveryUiState) -> some View {
        VStack(spacing: LocalBuzzDimens.space8) {
            HStack {
                Text("Free events only").font(LocalBuzzTextStyles.bodyLarge)
                Spacer()
                Toggle("", isOn: Binding(get: { uiState.freeOnly }, set: { viewModel.onAction(.setFreeOnly($0)) })).labelsHidden()
            }
            HStack {
                Text("Family-friendly only").font(LocalBuzzTextStyles.bodyLarge)
                Spacer()
                Toggle("", isOn: Binding(get: { uiState.familyFriendly }, set: { viewModel.onAction(.setFamilyFriendly($0)) })).labelsHidden()
            }
        }
    }

    private func radiusSection(_ uiState: TripEventDiscoveryUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("Search radius").font(LocalBuzzTextStyles.titleSmall)
            FilterChipRow(
                options: discoveryRadiusOptionsMiles.map { FilterChipOption(id: String($0), label: "\(Int($0)) mi") },
                selectedIds: [String(uiState.radiusMiles)],
                onToggle: { option in if let value = Double(option.id) { viewModel.onAction(.setRadiusMiles(value)) } }
            )
        }
    }

    @ViewBuilder
    private func quotaSection(_ uiState: TripEventDiscoveryUiState) -> some View {
        if let quota = uiState.quota {
            Text("Searches today: \(quota.used)/\(quota.limit) (\(quota.remaining) remaining)")
                .font(LocalBuzzTextStyles.bodySmall)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
        }
    }
}
