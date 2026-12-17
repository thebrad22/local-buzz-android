import SwiftUI
import UserNotifications

/// Ported from `feature/onboarding/NotificationsScreen.kt`: per-category
/// toggles, then a system notification-permission prompt (or its
/// already-resolved state).
struct NotificationsView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void

    private var rows: [(String, Bool, (Bool) -> Void)] {
        let prefs = viewModel.notificationPreferences
        return [
            ("Event reminders", prefs.savedEventReminders, { viewModel.notificationPreferences.savedEventReminders = $0 }),
            ("Event changes", prefs.eventChanges, { viewModel.notificationPreferences.eventChanges = $0 }),
            ("Expiring specials", prefs.expiringSpecials, { viewModel.notificationPreferences.expiringSpecials = $0 }),
            ("Weekend recommendations", prefs.weekendRecommendations, { viewModel.notificationPreferences.weekendRecommendations = $0 }),
            ("Buzz replies", prefs.buzzReplies, { viewModel.notificationPreferences.buzzReplies = $0 }),
            ("Business verification updates", prefs.businessVerification, { viewModel.notificationPreferences.businessVerification = $0 }),
            ("Business post expiration", prefs.businessPostExpiration, { viewModel.notificationPreferences.businessPostExpiration = $0 }),
            ("Trip reminders", prefs.tripReminders, { viewModel.notificationPreferences.tripReminders = $0 }),
            ("Marketing and promotions", prefs.marketing, { viewModel.notificationPreferences.marketing = $0 }),
        ]
    }

    var body: some View {
        OnboardingStepScaffold(
            step: .notifications,
            title: "Stay in the loop",
            subtitle: "Choose what you'd like to hear about — you can change this anytime in Account settings.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue
        ) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                ForEach(rows, id: \.0) { row in
                    HStack {
                        Text(row.0).font(LocalBuzzTextStyles.bodyLarge)
                        Spacer()
                        Toggle("", isOn: Binding(get: { row.1 }, set: row.2)).labelsHidden()
                    }
                }

                Divider()

                switch viewModel.notificationPermissionState {
                case .notRequested:
                    PrimaryButton(text: "Enable notifications", onClick: requestPermission, fullWidth: false)
                    SecondaryButton(
                        text: "Not now",
                        onClick: { viewModel.notificationPermissionState = .denied },
                        fullWidth: false
                    )
                case .granted:
                    Text("Notifications enabled.").font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.primary)
                case .denied:
                    Text("You can turn on notifications later from Account settings.")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                case .notApplicable:
                    EmptyView()
                }
            }
        }
    }

    private func requestPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
            DispatchQueue.main.async {
                viewModel.notificationPermissionState = granted ? .granted : .denied
                if granted { UIApplication.shared.registerForRemoteNotifications() }
            }
        }
    }
}
