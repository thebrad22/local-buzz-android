import SwiftUI

/// App version info — Android's `BuildConfig.VERSION_NAME`/`VERSION_CODE`.
enum AppVersionInfo {
    static var versionName: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0"
    }
    static var buildNumber: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "1"
    }
}

private struct InfoRow: View {
    let title: String
    var trailing: String?
    var showsChevron = false
    var action: (() -> Void)?

    var body: some View {
        Button { action?() } label: {
            HStack {
                Text(title).font(LocalBuzzTextStyles.bodyLarge).foregroundStyle(LocalBuzzColors.onSurface)
                Spacer(minLength: 0)
                if let trailing {
                    Text(trailing).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                if showsChevron {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
            .frame(minHeight: 56)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(action == nil)
    }
}

/// Mirrors Android's `HelpScreen`.
struct HelpScreen: View {
    let onOpenFeedback: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                InfoRow(title: "FAQ", showsChevron: true) { ExternalIntents.launchWebsite("https://localbuzz.app/help") }
                InfoRow(title: "Contact support", showsChevron: true) {
                    if let url = URL(string: "mailto:support@localbuzz.app") { UIApplication.shared.open(url) }
                }
                InfoRow(title: "Send feedback", showsChevron: true, action: onOpenFeedback)
                InfoRow(title: "Report a technical problem", showsChevron: true, action: onOpenFeedback)
                Text("LocalBuzz \(AppVersionInfo.versionName) (build \(AppVersionInfo.buildNumber))")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationTitle("Help")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// Mirrors Android's `AboutScreen`.
struct AboutScreen: View {
    let onOpenPrivacy: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                    Text("LocalBuzz").font(BusinessTextStyles.headlineSmall)
                    Text("Discover local events, specials, and businesses near you.")
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                .padding(LocalBuzzDimens.space16)
                InfoRow(title: "Version", trailing: AppVersionInfo.versionName)
                InfoRow(title: "Build number", trailing: AppVersionInfo.buildNumber)
                InfoRow(title: "Privacy and terms", showsChevron: true, action: onOpenPrivacy)
                Text("© \(Calendar.current.component(.year, from: Date())) LocalBuzz. All rights reserved.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationTitle("About")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// Mirrors Android's `PrivacyScreen`.
struct PrivacyScreen: View {
    let onOpenGuidelines: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                InfoRow(title: "Privacy Policy", showsChevron: true) { ExternalIntents.launchWebsite("https://localbuzz.app/privacy") }
                InfoRow(title: "Terms of Service", showsChevron: true) { ExternalIntents.launchWebsite("https://localbuzz.app/terms") }
                InfoRow(title: "Community Guidelines", showsChevron: true, action: onOpenGuidelines)
                Text("LocalBuzz never sells your personal data. Precise location, date of birth, and gender are private and never shown to other users.")
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .padding(LocalBuzzDimens.space16)
            }
        }
        .navigationTitle("Privacy and terms")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// Checkbox + label row (Android `Row { Checkbox; Text }`).
struct LabeledCheckbox: View {
    let isOn: Bool
    let label: String
    let onToggle: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            CheckboxButton(isOn: isOn, onToggle: onToggle)
            Text(label).font(LocalBuzzTextStyles.bodyMedium)
            Spacer(minLength: 0)
        }
    }
}
