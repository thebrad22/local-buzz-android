import SwiftUI

/// A focused, full-screen version of the Setup screen's inline category/
/// toggle/radius controls — reachable from Setup's "More filters" and from
/// the Results screen's own filter action, sharing the same
/// `TripEventDiscoveryViewModel` so a change here is immediately reflected
/// the next time Search runs.
struct TripEventDiscoveryFiltersScreen: View {
    @ObservedObject var viewModel: TripEventDiscoveryViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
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
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    Text("Search radius").font(LocalBuzzTextStyles.titleSmall)
                    FilterChipRow(
                        options: discoveryRadiusOptionsMiles.map { FilterChipOption(id: String($0), label: "\(Int($0)) mi") },
                        selectedIds: [String(uiState.radiusMiles)],
                        onToggle: { option in if let value = Double(option.id) { viewModel.onAction(.setRadiusMiles(value)) } }
                    )
                }
                PrimaryButton(text: "Done", onClick: onNavigateBack)
            }
            .padding(LocalBuzzDimens.space16)
        }
        .navigationTitle("Filters")
    }
}
