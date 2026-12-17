import SwiftUI

/// Ported from `BuzzThreadScreen.kt`.
struct BuzzThreadScreen: View {
    @ObservedObject var viewModel: BuzzThreadViewModel

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen(message: "Loading thread…")
            } else if let message = state.errorMessage {
                ErrorState(message: message, onRetry: viewModel.retry)
            } else if let root = state.rootMessage {
                VStack(spacing: 0) {
                    Text(root.deletedAt != nil ? "Message deleted" : (root.text ?? ""))
                        .font(LocalBuzzTextStyles.bodyLarge)
                        .foregroundStyle(LocalBuzzColors.onSurface)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(LocalBuzzDimens.space16)
                    Divider()
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 0) {
                            if state.replies.isEmpty {
                                Text("No replies yet")
                                    .font(LocalBuzzTextStyles.bodyMedium)
                                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                                    .padding(LocalBuzzDimens.space16)
                            }
                            ForEach(state.replies) { reply in
                                replyRow(reply, isOwn: reply.authorUid == state.myUid)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    HStack {
                        LocalBuzzTextField(
                            value: Binding(get: { state.replyText }, set: viewModel.onReplyTextChanged),
                            label: "Reply",
                            enabled: !state.isSending
                        )
                        Button(action: viewModel.sendReply) {
                            Image(systemName: "paperplane.fill")
                                .foregroundStyle(state.canSend ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant.opacity(0.4))
                                .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                        }
                        .disabled(!state.canSend)
                        .accessibilityLabel("Send reply")
                    }
                    .padding(LocalBuzzDimens.space8)
                }
            } else {
                EmptyState(title: "Message not found", description: "This message may have been deleted.")
            }
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("Thread")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func replyRow(_ message: BuzzMessage, isOwn: Bool) -> some View {
        let hidden = message.moderationStatus == .hidden || message.moderationStatus == .removed
        return HStack {
            Spacer().frame(width: isOwn ? LocalBuzzDimens.space32 : LocalBuzzDimens.space4)
            Text(message.deletedAt != nil ? "Message deleted" : (message.text ?? ""))
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(hidden ? LocalBuzzColors.onSurfaceVariant : LocalBuzzColors.onSurface)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, LocalBuzzDimens.space16).padding(.vertical, LocalBuzzDimens.space8)
    }
}
