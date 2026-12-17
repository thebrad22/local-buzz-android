import SwiftUI

/// Ported from `NotificationSettingsScreen.kt`.
struct NotificationSettingsScreen: View {
    @ObservedObject var viewModel: NotificationSettingsViewModel
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else if !state.isSignedIn {
                Text("Sign in to manage notification settings.")
                    .font(LocalBuzzTextStyles.bodyLarge)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .padding(LocalBuzzDimens.space16)
            } else if let message = state.errorMessage {
                ErrorState(message: message, onRetry: viewModel.retry)
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        permissionCard(state.permission)
                            .padding(LocalBuzzDimens.space16)
                        Divider()
                        ForEach(NotificationToggle.allCases, id: \.self) { toggle in
                            toggleRow(toggle, state.preferences)
                            Divider()
                        }
                    }
                }
            }
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("Notification settings")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.refreshPermission() }
        .onChange(of: scenePhase) { phase in
            if phase == .active { viewModel.refreshPermission() }
        }
        .businessTransientMessage(state.transientMessage, onShown: viewModel.transientMessageShown)
    }

    @ViewBuilder
    private func permissionCard(_ status: NotificationPermissionStatus) -> some View {
        switch status {
        case .notRequested:
            card(
                title: "Turn on notifications",
                body: "Get alerts for saved events, expiring specials, and Buzz replies. You choose exactly what to hear about below.",
                button: PrimaryButton(text: "Enable notifications", onClick: viewModel.requestPermission)
            )
        case .denied:
            card(
                title: "Notifications are off",
                body: "You turned off notifications. You can turn them back on any time.",
                button: PrimaryButton(text: "Enable notifications", onClick: viewModel.requestPermission)
            )
        case .permanentlyDenied:
            card(
                title: "Notifications are off",
                body: "Notifications are blocked in system settings. Open settings to turn them back on.",
                button: SecondaryButton(text: "Open settings", onClick: viewModel.openSystemSettings)
            )
        case .granted:
            Text("Notifications are enabled.")
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.primary)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(LocalBuzzDimens.space16)
                .background(LocalBuzzColors.surfaceVariant)
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func card<Action: View>(title: String, body text: String, button: Action) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text(title).font(LocalBuzzTextStyles.titleMedium).foregroundStyle(LocalBuzzColors.onSurface)
            Text(text).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            button
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(LocalBuzzDimens.space16)
        .background(LocalBuzzColors.surfaceVariant)
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func toggleRow(_ toggle: NotificationToggle, _ prefs: NotificationPreferences) -> some View {
        Toggle(isOn: Binding(
            get: { toggle.value(in: prefs) },
            set: { viewModel.setToggle(toggle, $0) }
        )) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                Text(toggle.title).font(LocalBuzzTextStyles.bodyLarge).foregroundStyle(LocalBuzzColors.onSurface)
                Text(toggle.detail).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .tint(LocalBuzzColors.primary)
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space8)
        .frame(minHeight: LocalBuzzDimens.minTouchTarget)
    }
}
