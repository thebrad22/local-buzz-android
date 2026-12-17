import SwiftUI

/// Destination search/current-location/manual/recents. Mirrors Android's
/// `feature.explore.ExploreDestinationScreen`.
struct ExploreDestinationScreen: View {
    @ObservedObject var viewModel: ExploreViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        let sheet = uiState.destinationSheet
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                LocalBuzzTextField(
                    value: Binding(get: { sheet.searchQuery }, set: { viewModel.onAction(.destinationSearchQueryChanged($0)) }),
                    label: "Search for a city",
                    leadingIcon: "mappin.circle.fill"
                )

                SecondaryButton(
                    text: sheet.isFetchingDeviceLocation ? "Locating…" : "Use current location",
                    onClick: { viewModel.onAction(.useCurrentLocation) },
                    enabled: !sheet.isFetchingDeviceLocation,
                    icon: "location.fill"
                )

                if let errorMessage = sheet.errorMessage {
                    Text(errorMessage).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
                }

                if sheet.isSearching {
                    ProgressView().padding(LocalBuzzDimens.space16)
                } else if !sheet.searchResults.isEmpty {
                    ForEach(sheet.searchResults.indices, id: \.self) { index in
                        destinationRow(sheet.searchResults[index])
                    }
                } else if !sheet.recentDestinations.isEmpty {
                    Text("Recent").font(LocalBuzzTextStyles.titleMedium)
                    ForEach(sheet.recentDestinations.indices, id: \.self) { index in
                        destinationRow(sheet.recentDestinations[index])
                    }
                }

                if !sheet.showManualEntry {
                    SecondaryButton(text: "Enter manually", onClick: { viewModel.onAction(.showManualDestinationEntry) })
                } else {
                    manualEntryForm(sheet)
                }

                if let active = uiState.activeLocation, !active.isDefault {
                    HStack(spacing: LocalBuzzDimens.space8) {
                        SecondaryButton(text: "Back to default", onClick: { viewModel.onAction(.clearDestinationToDefault) })
                        PrimaryButton(text: "Set as default", onClick: { viewModel.onAction(.setDestinationAsDefault) })
                    }
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
        .navigationTitle("Choose a location")
    }

    private func destinationRow(_ selection: LocationSelection) -> some View {
        HStack {
            Image(systemName: "mappin.circle.fill")
            Text(selection.label)
            Spacer()
        }
        .contentShape(Rectangle())
        .padding(.vertical, LocalBuzzDimens.space8)
        .frame(minHeight: LocalBuzzDimens.minTouchTarget)
        .onTapGesture { viewModel.onAction(.destinationSelected(selection)) }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }

    private func manualEntryForm(_ sheet: ExploreDestinationSheetUi) -> some View {
        VStack(spacing: LocalBuzzDimens.space8) {
            LocalBuzzTextField(value: Binding(get: { sheet.manualCity }, set: { viewModel.onAction(.manualDestinationCityChanged($0)) }), label: "City")
            LocalBuzzTextField(value: Binding(get: { sheet.manualState }, set: { viewModel.onAction(.manualDestinationStateChanged($0)) }), label: "State")
            LocalBuzzTextField(value: Binding(get: { sheet.manualCountry }, set: { viewModel.onAction(.manualDestinationCountryChanged($0)) }), label: "Country")
            LocalBuzzTextField(value: Binding(get: { sheet.manualPostalCode }, set: { viewModel.onAction(.manualDestinationPostalCodeChanged($0)) }), label: "Postal code")
            PrimaryButton(text: "Use this location", onClick: { viewModel.onAction(.submitManualDestination) })
        }
    }
}
