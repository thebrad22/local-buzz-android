import SwiftUI
import UIKit

/// Mirrors Android's `LocationSettingsScreen`.
struct LocationSettingsScreen: View {
    @ObservedObject var viewModel: LocationSettingsViewModel

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else {
                content(state)
            }
        }
        .navigationTitle("Location and radius")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.load() }
        .businessTransientMessage(state.errorMessage ?? state.savedMessage, onShown: {
            viewModel.errorShown()
            viewModel.savedMessageShown()
        })
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { state.showClearDefaultConfirmation }, set: { if !$0 { viewModel.dismissClearDefault() } }),
            title: "Clear default location?",
            text: "You'll need to set a new default location for onboarding-derived recommendations.",
            confirmLabel: "Clear",
            isDestructive: true,
            onConfirm: viewModel.confirmClearDefault,
            onDismiss: viewModel.dismissClearDefault
        )
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { state.showClearHistoryConfirmation }, set: { if !$0 { viewModel.dismissClearHistory() } }),
            title: "Clear recent locations?",
            text: "This removes your recent-location history. Your default location is not affected.",
            confirmLabel: "Clear",
            isDestructive: true,
            onConfirm: viewModel.confirmClearHistory,
            onDismiss: viewModel.dismissClearHistory
        )
    }

    private func content(_ state: LocationSettingsUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Default location").font(LocalBuzzTextStyles.titleSmall)
                Text(state.defaultLocationLabel ?? "No default location set")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .padding(.top, LocalBuzzDimens.space8)
                if state.defaultLocationLabel != nil {
                    textButton("Clear default location", action: viewModel.requestClearDefault)
                }

                Group {
                    if state.locationPermissionState == .deniedPermanently {
                        Text("Location access is off for LocalBuzz. Turn it on in Settings, or search below instead.")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        textButton("Open Settings") {
                            if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                        }
                    } else {
                        PrimaryButton(
                            text: "Use current location",
                            onClick: viewModel.useCurrentLocation,
                            isLoading: state.isFetchingDeviceLocation,
                            fullWidth: false,
                            icon: "location.fill"
                        )
                    }
                }
                .padding(.top, LocalBuzzDimens.space16)

                Divider().padding(.vertical, LocalBuzzDimens.space16)

                LocalBuzzTextField(
                    value: Binding(get: { state.locationQuery }, set: viewModel.onQueryChanged),
                    label: "Search city or ZIP",
                    leadingIcon: "mappin.and.ellipse"
                )
                if state.isSearchingLocation {
                    ProgressView().padding(.top, LocalBuzzDimens.space8)
                } else if !state.locationSearchResults.isEmpty {
                    VStack(spacing: 0) {
                        ForEach(Array(state.locationSearchResults.enumerated()), id: \.offset) { _, result in
                            Button { viewModel.selectSearchResult(result) } label: {
                                Text(result.label)
                                    .font(LocalBuzzTextStyles.bodyLarge)
                                    .foregroundStyle(LocalBuzzColors.onSurface)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(.vertical, LocalBuzzDimens.space12)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                if state.showManualLocationEntry {
                    manualEntry(state).padding(.top, LocalBuzzDimens.space8)
                } else {
                    textButton("Enter location manually", action: viewModel.showManualEntry)
                        .padding(.top, LocalBuzzDimens.space8)
                }

                Text("Search radius: \(state.searchRadiusMiles) miles")
                    .font(LocalBuzzTextStyles.titleSmall)
                    .padding(.top, LocalBuzzDimens.space24)
                Slider(
                    value: Binding(
                        get: { Double(state.searchRadiusMiles) },
                        set: { viewModel.updateRadius(Int($0)) }
                    ),
                    in: 1...100
                )
                .tint(LocalBuzzColors.primary)

                HStack {
                    Text("Recent locations").font(LocalBuzzTextStyles.titleSmall)
                    Spacer()
                    if !state.recentLocationLabels.isEmpty {
                        textButton("Clear", action: viewModel.requestClearHistory)
                    }
                }
                .padding(.top, LocalBuzzDimens.space24)
                if state.recentLocationLabels.isEmpty {
                    Text("No recent locations yet.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                } else {
                    ForEach(state.recentLocationLabels, id: \.self) { label in
                        Text(label)
                            .font(LocalBuzzTextStyles.bodyLarge)
                            .padding(.vertical, LocalBuzzDimens.space12)
                    }
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private func manualEntry(_ state: LocationSettingsUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            LocalBuzzTextField(value: Binding(get: { state.manualCity }, set: viewModel.setManualCity), label: "City")
            LocalBuzzTextField(value: Binding(get: { state.manualState }, set: viewModel.setManualState), label: "State or region")
            LocalBuzzTextField(value: Binding(get: { state.manualCountry }, set: viewModel.setManualCountry), label: "Country")
            LocalBuzzTextField(value: Binding(get: { state.manualPostalCode }, set: viewModel.setManualPostalCode), label: "ZIP / postal code (optional)")
            PrimaryButton(text: "Use this location", onClick: viewModel.submitManualLocation, fullWidth: false)
        }
    }

    private func textButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(title, action: action)
            .font(LocalBuzzTextStyles.labelLarge)
            .foregroundStyle(LocalBuzzColors.primary)
            .frame(minHeight: LocalBuzzDimens.minTouchTarget, alignment: .leading)
    }
}
