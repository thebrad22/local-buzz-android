import SwiftUI

/// The Home location-selector bottom sheet's content (`APP_SPEC.md`
/// §"Location selector bottom sheet"). Mirrors Android's
/// `feature.home.component.HomeLocationSheetContent`.
struct HomeLocationSheetContent: View {
    let uiState: HomeUiState
    let onAction: (HomeUiAction) -> Void

    var body: some View {
        ScrollView {
            let sheet = uiState.locationSheet
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                Text("Your location").font(LocalBuzzTextStyles.titleMedium)

                if let activeLocation = uiState.activeLocation {
                    Text(activeLocation.label).font(LocalBuzzTextStyles.titleSmall)
                    Text("Within \(uiState.activeRadiusMiles) miles").font(LocalBuzzTextStyles.bodyMedium)
                    Text(activeLocation.sourceDescription)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    if sheet.isCurrentLocationDefault {
                        Text("This is your default location")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.primary)
                    }
                } else {
                    Text("Location not configured").font(LocalBuzzTextStyles.titleSmall)
                }

                Divider()

                PrimaryButton(text: "Use Current Location", onClick: { onAction(.useCurrentLocation) }, isLoading: sheet.isFetchingDeviceLocation)

                LocalBuzzTextField(
                    value: Binding(get: { sheet.searchQuery }, set: { onAction(.searchLocationQueryChanged($0)) }),
                    label: "Search city or ZIP"
                )
                if sheet.isSearching {
                    ProgressView().padding(LocalBuzzDimens.space8)
                }
                ForEach(Array(sheet.searchResults.enumerated()), id: \.offset) { _, result in
                    locationResultRow(result) { onAction(.selectLocation(result)) }
                }

                if let errorMessage = sheet.errorMessage {
                    Text(errorMessage).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
                }

                if sheet.showManualEntry {
                    manualLocationEntry(sheet)
                } else {
                    SecondaryButton(text: "Enter Location Manually", onClick: { onAction(.showManualLocationEntry) })
                }

                Divider()

                HStack {
                    Text("Search radius: \(sheet.radiusMiles) mi").font(LocalBuzzTextStyles.bodyMedium)
                    Spacer()
                    Button("Change") { onAction(.openRadiusPicker) }
                }
                if sheet.showRadiusPicker {
                    radiusPicker(currentRadiusMiles: sheet.radiusMiles) { onAction(.changeRadius($0)) }
                }

                HStack(spacing: LocalBuzzDimens.space8) {
                    if !sheet.isCurrentLocationDefault, uiState.activeLocation != nil {
                        Button("Set as Default Location") { onAction(.setDefaultLocation) }
                    }
                    if uiState.activeLocation != nil, !sheet.isCurrentLocationDefault {
                        Button("Clear Temporary Location") { onAction(.clearTemporaryLocation) }
                    }
                }

                if !sheet.recentLocations.isEmpty {
                    Divider()
                    Text("Recent locations").font(LocalBuzzTextStyles.titleSmall)
                    ForEach(Array(sheet.recentLocations.enumerated()), id: \.offset) { _, recent in
                        locationResultRow(recent) { onAction(.selectLocation(recent)) }
                    }
                }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
            .padding(.vertical, LocalBuzzDimens.space8)
        }
    }

    @ViewBuilder
    private func locationResultRow(_ selection: LocationSelection, onClick: @escaping () -> Void) -> some View {
        Button(action: onClick) {
            Text(selection.label)
                .font(LocalBuzzTextStyles.bodyLarge)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.vertical, LocalBuzzDimens.space8)
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private func manualLocationEntry(_ sheet: LocationSheetUiState) -> some View {
        VStack(spacing: LocalBuzzDimens.space8) {
            LocalBuzzTextField(value: Binding(get: { sheet.manualCity }, set: { onAction(.manualCityChanged($0)) }), label: "City")
            LocalBuzzTextField(value: Binding(get: { sheet.manualState }, set: { onAction(.manualStateChanged($0)) }), label: "State / Region")
            LocalBuzzTextField(value: Binding(get: { sheet.manualCountry }, set: { onAction(.manualCountryChanged($0)) }), label: "Country")
            LocalBuzzTextField(
                value: Binding(get: { sheet.manualPostalCode }, set: { onAction(.manualPostalCodeChanged($0)) }),
                label: "Postal code (optional)"
            )
            PrimaryButton(text: "Save Location", onClick: { onAction(.submitManualLocation) })
        }
    }

    @ViewBuilder
    private func radiusPicker(currentRadiusMiles: Int, onSelect: @escaping (Int) -> Void) -> some View {
        let presetOptions = HomeLocationController.presetRadiiMiles.map { FilterChipOption(id: "\($0)", label: "\($0) mi") }
        FilterChipRow(
            options: presetOptions,
            selectedIds: ["\(currentRadiusMiles)"],
            onToggle: { option in if let value = Int(option.id) { onSelect(value) } }
        )
    }
}
