import SwiftUI

/// Live reaction tallies for one message — owns the `AsyncStream` subscription.
@MainActor
final class BuzzReactionsModel: ObservableObject {
    @Published private(set) var reactions: [BuzzReactionSummary] = []
    private var task: Task<Void, Never>?

    init(stream: AsyncStream<[BuzzReactionSummary]>?) {
        guard let stream else { return }
        task = Task { [weak self] in
            for await value in stream {
                if Task.isCancelled { return }
                self?.reactions = value
            }
        }
    }

    deinit { task?.cancel() }
}

struct BuzzMessageActions {
    var onReply: () -> Void
    var onOpenThread: () -> Void
    var onEdit: () -> Void
    var onDelete: () -> Void
    var onCopy: (String) -> Void
    var onReport: () -> Void
    var onBlockAuthor: () -> Void
    var onToggleReaction: (BuzzReactionEmoji) -> Void
    var onModeratorHide: () -> Void
    var onModeratorRemove: () -> Void
    var onModeratorRestore: () -> Void
    var onModeratorEscalate: () -> Void
    var onModeratorRecommendSuspension: () -> Void
}

/// Ported from `BuzzMessageBubble.kt`.
struct BuzzMessageBubble: View {
    let message: BuzzMessage
    let authorProfile: PublicProfile?
    let isOwnMessage: Bool
    let isEditable: Bool
    let isModerator: Bool
    let isPendingModeration: Bool
    let myUid: String?
    let actions: BuzzMessageActions
    @StateObject private var reactionsModel: BuzzReactionsModel

    init(
        message: BuzzMessage, authorProfile: PublicProfile?, isOwnMessage: Bool, isEditable: Bool, isModerator: Bool,
        isPendingModeration: Bool, myUid: String?, reactionsStream: @escaping () -> AsyncStream<[BuzzReactionSummary]>?, actions: BuzzMessageActions
    ) {
        self.message = message
        self.authorProfile = authorProfile
        self.isOwnMessage = isOwnMessage
        self.isEditable = isEditable
        self.isModerator = isModerator
        self.isPendingModeration = isPendingModeration
        self.myUid = myUid
        self.actions = actions
        // The autoclosure runs once, so the stream (and its Firestore listener) is created once per bubble.
        _reactionsModel = StateObject(wrappedValue: BuzzReactionsModel(stream: reactionsStream()))
    }

    private var isDeleted: Bool { message.deletedAt != nil }
    private var isHiddenOrRemoved: Bool { message.moderationStatus == .hidden || message.moderationStatus == .removed }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: LocalBuzzDimens.space8) {
                avatar
                Text(authorProfile?.displayName ?? "LocalBuzz member")
                    .font(LocalBuzzTextStyles.labelLarge)
                    .foregroundStyle(LocalBuzzColors.onSurface)
                if authorProfile?.supporterBadge == true {
                    Image(systemName: LocalBuzzIcons.verified)
                        .font(.system(size: LocalBuzzDimens.iconSizeSmall))
                        .foregroundStyle(LocalBuzzColors.secondary)
                        .accessibilityLabel("LocalBuzz Pro supporter")
                }
                Spacer(minLength: 0)
                Menu { menuItems } label: {
                    Image(systemName: "ellipsis")
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                }
                .accessibilityLabel("Message actions")
            }

            if message.replyToMessageId != nil {
                Button(action: actions.onOpenThread) {
                    Text("Replying in thread")
                        .font(LocalBuzzTextStyles.labelSmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
                .buttonStyle(.plain)
                .padding(.leading, LocalBuzzDimens.space32)
            }

            bodyContent

            if !isDeleted {
                reactionBar.padding(.leading, LocalBuzzDimens.space32).padding(.top, LocalBuzzDimens.space4)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, LocalBuzzDimens.space16)
        .padding(.vertical, LocalBuzzDimens.space4)
        .contentShape(Rectangle())
        .contextMenu { menuItems } // long-press, like Android's combinedClickable
    }

    @ViewBuilder
    private var bodyContent: some View {
        if isDeleted {
            Text("Message deleted")
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                .padding(.leading, LocalBuzzDimens.space32)
        } else if isHiddenOrRemoved && !isOwnMessage {
            Text("This message was removed for violating community guidelines.")
                .font(LocalBuzzTextStyles.bodyMedium)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                .padding(.leading, LocalBuzzDimens.space32)
        } else {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                if isHiddenOrRemoved && isOwnMessage {
                    Label("Hidden by moderation", systemImage: "eye.slash")
                        .font(LocalBuzzTextStyles.labelLarge)
                        .foregroundStyle(LocalBuzzColors.onSurface)
                        .padding(.horizontal, LocalBuzzDimens.space12)
                        .padding(.vertical, LocalBuzzDimens.space4)
                        .overlay(Capsule().stroke(LocalBuzzColors.outline))
                }
                if let text = message.text, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Text(text).font(LocalBuzzTextStyles.bodyLarge).foregroundStyle(LocalBuzzColors.onSurface)
                }
                if let imageUrl = message.imageUrl, let url = URL(string: imageUrl) {
                    AsyncImage(url: url) { image in image.resizable().scaledToFill() } placeholder: { LocalBuzzColors.surfaceVariant }
                        .frame(width: 200, height: 200)
                        .clipShape(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium))
                        .padding(.top, LocalBuzzDimens.space8)
                        .accessibilityLabel("Attached image")
                }
                HStack(spacing: LocalBuzzDimens.space4) {
                    Text(BuzzLogic.timestamp(message)).font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    if message.editedAt != nil {
                        Text("· edited").font(LocalBuzzTextStyles.labelSmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                    if isPendingModeration {
                        Text("· Reviewing…").font(LocalBuzzTextStyles.labelSmall).foregroundStyle(BuzzColors.tertiary)
                    }
                }
            }
            .padding(.leading, LocalBuzzDimens.space32)
        }
    }

    private var avatar: some View {
        ZStack {
            Circle().fill(LocalBuzzColors.surfaceVariant)
            if let photoUrl = authorProfile?.photoUrl, !photoUrl.isEmpty, let url = URL(string: photoUrl) {
                AsyncImage(url: url) { $0.resizable().scaledToFill() } placeholder: { Color.clear }.clipShape(Circle())
            } else {
                Text(authorProfile?.displayName?.first.map { String($0).uppercased() } ?? "?")
                    .font(LocalBuzzTextStyles.label)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
        }
        .frame(width: 28, height: 28)
    }

    private var reactionBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: LocalBuzzDimens.space4) {
                ForEach(reactionsModel.reactions, id: \.emoji) { summary in
                    Button { actions.onToggleReaction(summary.emoji) } label: {
                        Text("\(summary.emoji.emoji) \(summary.count)")
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(LocalBuzzColors.onSurface)
                            .padding(.horizontal, LocalBuzzDimens.space12)
                            .padding(.vertical, LocalBuzzDimens.space4)
                            .overlay(Capsule().stroke(summary.reactedByMe ? LocalBuzzColors.primary : LocalBuzzColors.outline))
                    }
                    .buttonStyle(.plain)
                }
                Menu {
                    ForEach(BuzzReactionEmoji.allCases, id: \.self) { emoji in
                        Button(emoji.emoji) { actions.onToggleReaction(emoji) }
                    }
                } label: {
                    Text("+").font(LocalBuzzTextStyles.titleMedium).foregroundStyle(LocalBuzzColors.onSurface)
                        .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                }
            }
        }
    }

    @ViewBuilder
    private var menuItems: some View {
        if !isDeleted {
            Button { actions.onReply() } label: { Label("Reply", systemImage: "arrowshape.turn.up.left") }
            Button("View thread") { actions.onOpenThread() }
            Button { actions.onCopy(message.text ?? "") } label: { Label("Copy", systemImage: "doc.on.doc") }
        }
        if isOwnMessage && !isDeleted {
            if isEditable {
                Button { actions.onEdit() } label: { Label("Edit", systemImage: "pencil") }
            }
            Button(role: .destructive) { actions.onDelete() } label: { Label("Delete", systemImage: "trash") }
        }
        if !isOwnMessage && !isDeleted {
            Button { actions.onReport() } label: { Label("Report", systemImage: "flag") }
            Button { actions.onBlockAuthor() } label: { Label("Block user", systemImage: "nosign") }
        }
        if isModerator && !isDeleted {
            if isHiddenOrRemoved {
                Button { actions.onModeratorRestore() } label: { Label("Restore (moderator)", systemImage: "arrow.uturn.backward") }
            } else {
                Button { actions.onModeratorHide() } label: { Label("Hide (moderator)", systemImage: "eye.slash") }
                Button { actions.onModeratorRemove() } label: { Label("Remove (moderator)", systemImage: "hammer") }
            }
            Button("Escalate") { actions.onModeratorEscalate() }
            Button("Recommend suspension") { actions.onModeratorRecommendSuspension() }
        }
    }
}
