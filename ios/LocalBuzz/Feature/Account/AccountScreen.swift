import SwiftUI

/// Account home — Android's `AccountRoute`/`AccountScreen`. Sections and
/// row order are verbatim.
struct AccountScreen: View {
    @ObservedObject var viewModel: AccountViewModel
    let onEditProfile: () -> Void
    let onOpenSaved: () -> Void
    let onOpenTrips: () -> Void
    let onOpenBusinesses: () -> Void
    let onOpenSubscription: () -> Void
    let onOpenLocation: () -> Void
    let onOpenInterests: () -> Void
    let onOpenNotifications: () -> Void
    let onOpenBlockedUsers: () -> Void
    let onOpenPrivacy: () -> Void
    let onOpenHelp: () -> Void
    let onOpenFeedback: () -> Void
    let onOpenAbout: () -> Void
    let onOpenExport: () -> Void
    let onOpenDelete: () -> Void
    let onSignedOut: () -> Void

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else if let message = state.errorMessage {
                ErrorState(message: message, onRetry: viewModel.load)
            } else {
                list(state)
            }
        }
        .navigationTitle("Account")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.start() }
        .onChange(of: state.didSignOut) { didSignOut in
            if didSignOut { onSignedOut() }
        }
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { state.isSignOutDialogVisible }, set: { if !$0 { viewModel.onSignOutDismissed() } }),
            title: "Sign out?",
            text: "You'll need to sign in again to access your saved items, trips, and Buzz activity.",
            confirmLabel: "Sign out",
            isDestructive: true,
            onConfirm: viewModel.onSignOutConfirmed,
            onDismiss: viewModel.onSignOutDismissed
        )
    }

    private func list(_ state: AccountUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ProfileHeader(state: state)
                section("Your content")
                AccountRow(title: "Edit profile", icon: "pencil", action: onEditProfile)
                AccountRow(title: "Saved items", icon: "bookmark", action: onOpenSaved)
                AccountRow(title: "My trips", icon: "suitcase", action: onOpenTrips)
                AccountRow(title: "My businesses", icon: "storefront", action: onOpenBusinesses)
                section("Settings")
                AccountRow(title: "Subscription", icon: "crown", action: onOpenSubscription)
                AccountRow(title: "Location and radius", icon: "location", action: onOpenLocation)
                AccountRow(title: "Interests", icon: "heart", action: onOpenInterests)
                AccountRow(title: "Notifications", icon: "bell", action: onOpenNotifications)
                AccountRow(title: "Blocked users", icon: "nosign", action: onOpenBlockedUsers)
                section("Support and legal")
                AccountRow(title: "Privacy and terms", icon: "hand.raised", action: onOpenPrivacy)
                AccountRow(title: "Help", icon: "questionmark.circle", action: onOpenHelp)
                AccountRow(title: "Send feedback", icon: "exclamationmark.bubble", action: onOpenFeedback)
                AccountRow(title: "About", icon: "person", action: onOpenAbout)
                section("Your data")
                AccountRow(title: "Export my data", icon: "square.and.arrow.down", action: onOpenExport)
                AccountRow(title: "Delete account", icon: "trash", action: onOpenDelete)
                Divider().padding(.top, LocalBuzzDimens.space8)
                AccountRow(title: "Sign out", icon: "rectangle.portrait.and.arrow.right", showsChevron: false, action: viewModel.onSignOutTapped)
            }
        }
    }

    private func section(_ title: String) -> some View {
        Text(title)
            .font(LocalBuzzTextStyles.titleSmall)
            .foregroundStyle(LocalBuzzColors.primary)
            .padding(.horizontal, LocalBuzzDimens.space16)
            .padding(.top, LocalBuzzDimens.space16)
            .padding(.bottom, LocalBuzzDimens.space4)
    }
}

private struct ProfileHeader: View {
    let state: AccountUiState

    var body: some View {
        HStack(spacing: LocalBuzzDimens.space16) {
            avatar
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                HStack(spacing: LocalBuzzDimens.space4) {
                    Text(state.displayName).font(LocalBuzzTextStyles.titleMedium)
                    if state.supporterBadge {
                        Image(systemName: "star.fill").foregroundStyle(LocalBuzzColors.secondary)
                    }
                }
                if let area = state.approximateAreaLabel {
                    Text(area)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                if !state.planBadge.label.isEmpty {
                    Text(state.planBadge.label)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(state.planBadge == .billingIssue ? LocalBuzzColors.error : LocalBuzzColors.secondary)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(LocalBuzzDimens.space16)
    }

    @ViewBuilder
    private var avatar: some View {
        if let urlString = state.photoUrl, let url = URL(string: urlString) {
            AsyncImage(url: url) { image in
                image.resizable().scaledToFill()
            } placeholder: {
                LocalBuzzColors.surfaceVariant
            }
            .frame(width: 64, height: 64)
            .clipShape(Circle())
        } else {
            Circle()
                .fill(LocalBuzzColors.surfaceVariant)
                .frame(width: 64, height: 64)
                .overlay { Image(systemName: "person.fill").foregroundStyle(LocalBuzzColors.onSurfaceVariant) }
        }
    }
}

struct AccountRow: View {
    let title: String
    let icon: String
    var showsChevron: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: LocalBuzzDimens.space16) {
                Image(systemName: icon)
                    .frame(width: LocalBuzzDimens.iconSizeMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                Text(title)
                    .font(LocalBuzzTextStyles.bodyLarge)
                    .foregroundStyle(LocalBuzzColors.onSurface)
                Spacer(minLength: 0)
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
    }
}
