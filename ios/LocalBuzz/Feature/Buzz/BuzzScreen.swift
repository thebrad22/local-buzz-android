import SwiftUI

/// Ported from `BuzzScreen.kt`.
struct BuzzScreen: View {
    @ObservedObject var viewModel: BuzzViewModel

    var body: some View {
        Group {
            switch viewModel.uiState {
            case .entitlementLoading: LoadingScreen(message: "Loading The Buzz…")
            case .subscriptionRequired(let isRestoring, let errorMessage):
                BuzzSubscriptionGate(isRestoring: isRestoring, errorMessage: errorMessage, onOpen: viewModel.openSubscription, onRestore: viewModel.restoreAccess)
            case .channelLoading: LoadingScreen(message: "Finding your local channel…")
            case .noChannelNearby:
                EmptyState(
                    title: "No LocalBuzz channel near you yet",
                    description: "We haven't opened a Buzz channel in your area yet. Check back soon.",
                    icon: LocalBuzzIcons.buzzOutlined
                )
            case .channelError(let message): ErrorState(message: message, onRetry: viewModel.retryLoadChannel)
            case .content(let content): BuzzChannelContent(viewModel: viewModel, state: content)
            }
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("The Buzz")
        .navigationBarTitleDisplayMode(.inline)
        .buzzToast(viewModel.toast, onShown: viewModel.toastShown)
    }
}

private struct BuzzSubscriptionGate: View {
    let isRestoring: Bool
    let errorMessage: String?
    let onOpen: () -> Void
    let onRestore: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Spacer()
            VStack(alignment: .leading, spacing: 0) {
                Image(systemName: "rosette")
                    .font(.system(size: LocalBuzzDimens.iconSizeMedium))
                    .foregroundStyle(LocalBuzzColors.secondary)
                    .padding(.bottom, LocalBuzzDimens.space16)
                Text("LocalBuzz Pro")
                    .font(LocalBuzzTextStyles.labelLarge)
                    .foregroundStyle(LocalBuzzColors.onSurface)
                    .padding(.horizontal, LocalBuzzDimens.space12)
                    .padding(.vertical, LocalBuzzDimens.space8)
                    .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.small).stroke(LocalBuzzColors.outline))
                Text("Join the conversation with LocalBuzz Pro")
                    .font(BusinessTextStyles.headlineSmall)
                    .foregroundStyle(LocalBuzzColors.onSurface)
                    .padding(.top, LocalBuzzDimens.space12).padding(.bottom, LocalBuzzDimens.space8)
                Text("The Buzz is real-time, local community chat — replies, reactions, and channel access are part of LocalBuzz Pro.")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                VStack(spacing: LocalBuzzDimens.space12) {
                    PrimaryButton(text: "View Pro Plans", onClick: onOpen)
                    Button(action: onRestore) {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if isRestoring { ProgressView() }
                            Text("Restore access").font(LocalBuzzTextStyles.labelLarge)
                        }
                        .foregroundStyle(LocalBuzzColors.primary)
                        .frame(minHeight: LocalBuzzDimens.minTouchTarget)
                    }
                    .disabled(isRestoring)
                }
                .padding(.top, LocalBuzzDimens.space24)
                if let errorMessage {
                    Text(errorMessage)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.error)
                        .padding(.top, LocalBuzzDimens.space12)
                }
            }
            Spacer()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(LocalBuzzDimens.space24)
    }
}

private struct BuzzChannelContent: View {
    @ObservedObject var viewModel: BuzzViewModel
    let state: BuzzContent

    var body: some View {
        VStack(spacing: 0) {
            header
            if !state.isGuidelinesBannerDismissed {
                HStack {
                    Text("Be kind and keep it local. Read the full community guidelines before posting.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurface)
                    Spacer(minLength: 0)
                    Button("Got it", action: viewModel.dismissGuidelines)
                        .font(LocalBuzzTextStyles.labelLarge)
                        .foregroundStyle(LocalBuzzColors.primary)
                }
                .padding(LocalBuzzDimens.space12)
                .background(LocalBuzzColors.surfaceVariant)
                .clipShape(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium))
                .padding(.horizontal, LocalBuzzDimens.space16)
            }
            switch state.connection {
            case .offline: OfflineBanner(message: "You're offline — messages will send when reconnected")
            case .reconnecting: OfflineBanner(message: "Reconnecting…")
            case .online: EmptyView()
            }

            if state.messages.isEmpty {
                EmptyState(
                    title: "The conversation starts here",
                    description: "Be the first to say hello in your local Buzz channel.",
                    icon: LocalBuzzIcons.buzzOutlined
                )
                .frame(maxHeight: .infinity)
            } else {
                messageList
            }

            if let target = state.replyTarget {
                HStack {
                    Text("Replying to: \(String((target.text ?? "").prefix(60)))")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        .lineLimit(1)
                    Spacer(minLength: 0)
                    Button("Cancel", action: viewModel.cancelReply)
                        .font(LocalBuzzTextStyles.labelLarge)
                        .foregroundStyle(LocalBuzzColors.primary)
                }
                .padding(.horizontal, LocalBuzzDimens.space16).padding(.vertical, LocalBuzzDimens.space4)
            }

            BuzzComposer(
                text: state.composerText,
                onTextChanged: viewModel.composerTextChanged,
                pendingImageURL: state.pendingImageURL,
                isUploadingImage: state.isUploadingImage,
                onImageSelected: { viewModel.imageSelected($0) },
                onClearImage: viewModel.clearAttachedImage,
                isSending: state.isSending,
                canSend: state.canSend,
                slowModeRemainingSeconds: state.slowModeRemainingSeconds,
                isEditing: state.editingMessageId != nil,
                onCancelEdit: viewModel.cancelEdit,
                onSend: viewModel.sendOrEdit
            )
        }
    }

    private var header: some View {
        HStack {
            HStack(spacing: LocalBuzzDimens.space8) {
                Circle().fill(connectionColor).frame(width: 8, height: 8).accessibilityLabel(connectionLabel)
                Text(BuzzLogic.headerLabel(state.channel))
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                if state.channel.slowModeSeconds > 0 {
                    Image(systemName: LocalBuzzIcons.brandMark)
                        .font(.system(size: LocalBuzzDimens.iconSizeSmall))
                        .foregroundStyle(LocalBuzzColors.secondary)
                        .accessibilityLabel("Slow mode: 1 message per \(state.channel.slowModeSeconds)s")
                }
            }
            Spacer(minLength: 0)
            Button(action: viewModel.openGuidelines) {
                Image(systemName: "questionmark.circle")
                    .foregroundStyle(LocalBuzzColors.onSurface)
                    .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
            }
            .accessibilityLabel("Community guidelines")
        }
        .padding(.horizontal, LocalBuzzDimens.space16).padding(.vertical, LocalBuzzDimens.space8)
    }

    private var connectionColor: Color {
        switch state.connection {
        case .online: return LocalBuzzColors.primary
        case .offline: return LocalBuzzColors.error
        case .reconnecting: return BuzzColors.tertiary
        }
    }

    private var connectionLabel: String {
        switch state.connection {
        case .online: return "Connected"
        case .offline: return "Offline"
        case .reconnecting: return "Reconnecting"
        }
    }

    private var messageList: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 0) {
                    if state.isLoadingOlderMessages { ProgressView().padding(LocalBuzzDimens.space16) }
                    ForEach(state.messages) { message in
                        BuzzMessageBubble(
                            message: message,
                            authorProfile: state.authorProfiles[message.authorUid],
                            isOwnMessage: message.authorUid == state.myUid,
                            isEditable: BuzzLogic.isWithinEditWindow(message),
                            isModerator: state.isModerator,
                            isPendingModeration: state.pendingModerationMessageIds.contains(message.id),
                            myUid: state.myUid,
                            reactionsStream: { viewModel.reactionsStream(messageId: message.id) },
                            actions: actions(for: message)
                        )
                        .id(message.id)
                        .onAppear {
                            // Near the top of the loaded window → page older messages (Android: first visible index <= 2).
                            if let index = state.messages.firstIndex(where: { $0.id == message.id }), index <= 2 {
                                viewModel.loadOlderMessages()
                            }
                        }
                    }
                }
            }
            .onChange(of: state.messages.last?.id) { lastId in
                // Newest-last: follow new messages.
                if let lastId { withAnimation { proxy.scrollTo(lastId, anchor: .bottom) } }
            }
            .onAppear {
                if let lastId = state.messages.last?.id { proxy.scrollTo(lastId, anchor: .bottom) }
            }
        }
    }

    private func actions(for message: BuzzMessage) -> BuzzMessageActions {
        BuzzMessageActions(
            onReply: { viewModel.replyToMessage(message) },
            onOpenThread: { viewModel.openThread(message.id) },
            onEdit: { viewModel.startEdit(message) },
            onDelete: { viewModel.deleteMessage(message.id) },
            onCopy: { text in UIPasteboard.general.string = text; viewModel.copiedToClipboard() },
            onReport: { viewModel.reportMessage(message.id) },
            onBlockAuthor: { viewModel.blockAuthor(message.authorUid) },
            onToggleReaction: { viewModel.toggleReaction(messageId: message.id, emoji: $0) },
            onModeratorHide: { viewModel.moderatorHide(message.id) },
            onModeratorRemove: { viewModel.moderatorRemove(message.id) },
            onModeratorRestore: { viewModel.moderatorRestore(message.id) },
            onModeratorEscalate: { viewModel.moderatorEscalate(message.id) },
            onModeratorRecommendSuspension: { viewModel.moderatorRecommendSuspension(message.id) }
        )
    }
}

/// A transient bottom toast — iOS stand-in for Android's `Snackbar`.
extension View {
    func buzzToast(_ message: String?, onShown: @escaping () -> Void) -> some View {
        overlay(alignment: .bottom) {
            if let message {
                Text(message)
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.surface)
                    .padding(.horizontal, LocalBuzzDimens.space16).padding(.vertical, LocalBuzzDimens.space12)
                    .background(LocalBuzzColors.onSurface)
                    .clipShape(RoundedRectangle(cornerRadius: LocalBuzzShapes.small))
                    .padding(.bottom, 96)
                    .transition(.opacity)
                    .task(id: message) {
                        try? await Task.sleep(nanoseconds: 3_000_000_000)
                        onShown()
                    }
            }
        }
        .animation(.easeInOut(duration: 0.2), value: message)
    }
}
