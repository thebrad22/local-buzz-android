import SwiftUI

/// Ported from `BlockedUsersScreen.kt`.
struct BlockedUsersScreen: View {
    @ObservedObject var viewModel: BlockedUsersViewModel

    private static let dateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "MMM d, yyyy"
        return formatter
    }()

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else if state.blockedUsers.isEmpty {
                EmptyState(
                    title: "No blocked users",
                    description: "Users you block won't be able to message you or see your Buzz activity.",
                    icon: LocalBuzzIcons.emptyInbox
                )
            } else {
                List(state.blockedUsers) { user in
                    HStack(spacing: LocalBuzzDimens.space16) {
                        avatar(user)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(user.displayName).font(LocalBuzzTextStyles.bodyLarge).foregroundStyle(LocalBuzzColors.onSurface)
                            if let supporting = user.supportingText(formatter: Self.dateFormatter) {
                                Text(supporting).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                            }
                        }
                        Spacer(minLength: 0)
                        Button("Unblock") { viewModel.unblockRequested(user.blockedUid) }
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(LocalBuzzColors.primary)
                            .buttonStyle(.plain)
                    }
                    .listRowBackground(LocalBuzzColors.surface)
                }
                .listStyle(.plain)
            }
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("Blocked users")
        .navigationBarTitleDisplayMode(.inline)
        .businessTransientMessage(state.errorMessage, onShown: viewModel.errorShown)
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { state.pendingUnblockUid != nil }, set: { if !$0 { viewModel.unblockDismissed() } }),
            title: "Unblock this user?",
            text: "They'll be able to see your public activity and interact with you again.",
            confirmLabel: "Unblock",
            onConfirm: viewModel.unblockConfirmed,
            onDismiss: viewModel.unblockDismissed
        )
    }

    @ViewBuilder
    private func avatar(_ user: BlockedUserUi) -> some View {
        ZStack {
            Circle().fill(LocalBuzzColors.surfaceVariant)
            if let photoUrl = user.photoUrl, !photoUrl.isEmpty, let url = URL(string: photoUrl) {
                AsyncImage(url: url) { image in image.resizable().scaledToFill() } placeholder: { Image(systemName: LocalBuzzIcons.accountFilled) }
                    .clipShape(Circle())
            } else {
                Image(systemName: LocalBuzzIcons.accountFilled).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .frame(width: 40, height: 40)
    }
}
