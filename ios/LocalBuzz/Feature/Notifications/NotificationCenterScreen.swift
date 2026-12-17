import SwiftUI

/// Icon for a notification type. Mirrors Android's `NotificationRow` icon mapping.
func notificationIcon(for type: String) -> String {
    switch type {
    case NotificationTypes.eventReminder, NotificationTypes.eventUpdated, NotificationTypes.eventCancelled:
        return LocalBuzzIcons.calendar
    case NotificationTypes.specialExpiring: return LocalBuzzIcons.coupon
    case NotificationTypes.weekendRecommendation: return LocalBuzzIcons.exploreFilled
    case NotificationTypes.buzzReply, NotificationTypes.buzzReaction: return LocalBuzzIcons.buzzFilled
    case NotificationTypes.businessVerification, NotificationTypes.businessPostExpiring: return LocalBuzzIcons.business
    case NotificationTypes.tripReminder: return LocalBuzzIcons.tripsFilled
    case NotificationTypes.dataExportReady, NotificationTypes.accountDeletionUpdate: return LocalBuzzIcons.accountFilled
    default: return LocalBuzzIcons.notification
    }
}

/// The Notification Center feed. Ported from `NotificationCenterScreen.kt`.
struct NotificationCenterScreen: View {
    @ObservedObject var viewModel: NotificationCenterViewModel
    let onOpenSettings: () -> Void
    let onOpenDetail: (String) -> Void
    let onNavigate: (NotificationDestination) -> Void

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else if !state.isSignedIn {
                centered("Sign in to see your notifications.")
            } else if let message = state.errorMessage {
                ErrorState(message: message, onRetry: viewModel.retry)
            } else if state.visibleItems.isEmpty {
                EmptyState(
                    title: "No notifications yet",
                    description: "We'll let you know when something local happens.",
                    icon: LocalBuzzIcons.emptyInbox
                )
            } else {
                feed(state)
            }
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("Notifications")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Menu {
                    Button("Notification settings", action: onOpenSettings)
                } label: {
                    Image(systemName: "ellipsis")
                }
            }
        }
        .businessTransientMessage(state.transientMessage, onShown: viewModel.transientMessageShown)
    }

    private func centered(_ text: String) -> some View {
        Text(text)
            .font(LocalBuzzTextStyles.bodyLarge)
            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .padding(LocalBuzzDimens.space16)
    }

    private func feed(_ state: NotificationCenterUiState) -> some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                if state.hasUnread {
                    Button(action: viewModel.markAllRead) {
                        Text("Mark all as read")
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(LocalBuzzColors.primary)
                            .frame(maxWidth: .infinity, minHeight: LocalBuzzDimens.minTouchTarget)
                    }
                    Divider()
                }
                ForEach(state.visibleItems) { item in
                    NotificationRowView(
                        item: item,
                        isUnread: state.isUnread(item),
                        onTap: {
                            viewModel.markRead(item.id)
                            let destination = resolveNotificationDestination(type: item.type, data: item.data)
                            onNavigate(destination)
                        },
                        onViewDetails: { onOpenDetail(item.id) },
                        onToggleRead: {
                            if state.isUnread(item) { viewModel.markRead(item.id) } else { viewModel.markUnread(item.id) }
                        },
                        onDismiss: { viewModel.dismiss(item.id) }
                    )
                    Divider()
                }
                if state.canLoadMore {
                    Button(action: viewModel.loadMore) {
                        Text(state.isLoadingMore ? "Loading…" : "Load more")
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(LocalBuzzColors.primary)
                            .frame(maxWidth: .infinity, minHeight: LocalBuzzDimens.minTouchTarget)
                    }
                    .disabled(state.isLoadingMore)
                }
            }
        }
    }
}

private struct NotificationRowView: View {
    let item: AppNotification
    let isUnread: Bool
    let onTap: () -> Void
    let onViewDetails: () -> Void
    let onToggleRead: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: LocalBuzzDimens.space12) {
            Button(action: onTap) {
                HStack(alignment: .top, spacing: LocalBuzzDimens.space12) {
                    ZStack {
                        Circle().fill(LocalBuzzColors.primaryContainer)
                        Image(systemName: notificationIcon(for: item.type))
                            .foregroundStyle(LocalBuzzColors.onPrimaryContainer)
                    }
                    .frame(width: LocalBuzzDimens.iconSizeLarge + LocalBuzzDimens.space16,
                           height: LocalBuzzDimens.iconSizeLarge + LocalBuzzDimens.space16)

                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                        Text(item.title)
                            .font(isUnread ? LocalBuzzTextStyles.titleMedium : LocalBuzzTextStyles.titleSmall)
                            .foregroundStyle(LocalBuzzColors.onSurface)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                        if let body = item.body, !body.isEmpty {
                            Text(body)
                                .font(LocalBuzzTextStyles.bodyMedium)
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                                .lineLimit(3)
                                .multilineTextAlignment(.leading)
                        }
                        let time = NotificationTimeFormatter.format(item.createdAt)
                        if !time.isEmpty {
                            Text(time)
                                .font(LocalBuzzTextStyles.bodySmall)
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .buttonStyle(.plain)

            if isUnread {
                Circle().fill(LocalBuzzColors.primary).frame(width: 12, height: 12).padding(.top, LocalBuzzDimens.space8)
            }
            Menu {
                Button("View details", action: onViewDetails)
                Button(isUnread ? "Mark as read" : "Mark as unread", action: onToggleRead)
                Button("Dismiss", action: onDismiss)
            } label: {
                Image(systemName: "ellipsis")
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
            }
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space12)
        .background(isUnread ? LocalBuzzColors.surfaceVariant : LocalBuzzColors.surface)
    }
}
