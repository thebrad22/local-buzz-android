import SwiftUI
import UIKit

/// Ported from `feature/onboarding/LocationScreen.kt`: current-location
/// button (permission-gated), search field with live results, manual entry
/// fallback, and "Set location later".
struct LocationView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void

    var body: some View {
        OnboardingStepScaffold(
            step: .location,
            title: "Where are you exploring from?",
            subtitle: "This powers everything nearby. We only ever use an approximate area — never your exact address.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue
        ) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
                if let selection = viewModel.locationSelection {
                    HStack(spacing: LocalBuzzDimens.space8) {
                        Image(systemName: "checkmark.circle.fill").foregroundStyle(LocalBuzzColors.primary)
                        Text(selection.label).font(LocalBuzzTextStyles.titleMedium)
                    }
                }

                if viewModel.locationPermissionState == .deniedPermanently {
                    Text("Location access is off for LocalBuzz. Turn it on in Settings, or search below instead.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    Button("Open Settings") {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                } else {
                    PrimaryButton(
                        text: "Use current location",
                        onClick: viewModel.useCurrentLocationTapped,
                        isLoading: viewModel.isFetchingDeviceLocation,
                        fullWidth: false,
                        icon: "location.fill"
                    )
                }

                Divider()

                LocalBuzzTextField(
                    value: $viewModel.locationQuery,
                    label: "City or ZIP code",
                    placeholder: "e.g. Austin, TX",
                    leadingIcon: "mappin.and.ellipse"
                )
                .onChange(of: viewModel.locationQuery) { _, newValue in
                    viewModel.locationQueryChanged(newValue)
                }

                if viewModel.isSearchingLocation {
                    ProgressView()
                } else if !viewModel.locationSearchResults.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        ForEach(viewModel.locationSearchResults, id: \.label) { result in
                            Button {
                                viewModel.locationSearchResultSelected(result)
                            } label: {
                                Text(result.label).frame(maxWidth: .infinity, alignment: .leading)
                            }
                            .padding(.vertical, LocalBuzzDimens.space8)
                        }
                    }
                } else if !viewModel.locationQuery.isEmpty {
                    Text("No matches yet — keep typing, or enter it manually below.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }

                if let error = viewModel.locationErrorMessage {
                    Text(error).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
                }

                if viewModel.showManualLocationEntry {
                    manualLocationEntry
                } else {
                    Button("Enter location manually", action: viewModel.showManualLocationEntryTapped)
                        .font(LocalBuzzTextStyles.bodyMedium)
                }

                SecondaryButton(text: "Set location later", onClick: viewModel.setLocationLater, fullWidth: false)
            }
        }
    }

    private var manualLocationEntry: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
            LocalBuzzTextField(value: $viewModel.manualCity, label: "City")
            LocalBuzzTextField(value: $viewModel.manualState, label: "State or region")
            LocalBuzzTextField(value: $viewModel.manualCountry, label: "Country")
            LocalBuzzTextField(value: $viewModel.manualPostalCode, label: "ZIP / postal code (optional)")
            PrimaryButton(text: "Use this location", onClick: viewModel.submitManualLocation, fullWidth: false)
        }
    }
}
