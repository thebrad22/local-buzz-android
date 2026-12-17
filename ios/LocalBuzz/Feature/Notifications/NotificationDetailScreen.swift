import SwiftUI

/// Ported from `NotificationDetailScreen.kt`.
struct NotificationDetailScreen: View {
    @ObservedObject var viewModel: NotificationDetailViewModel
    let onOpen: (NotificationDestination) -> Void

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else if let message = state.errorMessage {
                ErrorState(message: message, onRetry: viewModel.load)
            } else if let notification = state.notification {
                ScrollView {
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                        if let imageUrl = notification.imageUrl, let url = URL(string: imageUrl), SafeUrl.isSafe(imageUrl) {
                            AsyncImageCard(contentDescription: notification.title, imageUrl: url)
                        }
                        Text(notification.title)
                            .font(BusinessTextStyles.headlineSmall)
                            .foregroundStyle(LocalBuzzColors.onSurface)
                        let time = NotificationTimeFormatter.format(notification.createdAt)
                        if !time.isEmpty {
                            Text(time)
                                .font(LocalBuzzTextStyles.bodySmall)
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }
                        if let body = notification.body, !body.isEmpty {
                            Text(body)
                                .font(LocalBuzzTextStyles.bodyLarge)
                                .foregroundStyle(LocalBuzzColors.onSurface)
                        }
                        if state.showsOpenButton, let destination = state.destination {
                            PrimaryButton(text: "Open", onClick: { onOpen(destination) })
                        }
                    }
                    .padding(LocalBuzzDimens.space16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("Notification")
        .navigationBarTitleDisplayMode(.inline)
    }
}
