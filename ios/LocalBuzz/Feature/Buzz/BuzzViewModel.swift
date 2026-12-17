import Foundation

/// Mirrors Android's `BuzzViewModel`.
@MainActor
final class BuzzViewModel: ObservableObject {
    @Published private(set) var uiState: BuzzUiState = .entitlementLoading
    /// One-shot toast text (Android's snackbar effect). The view clears it via `toastShown()`.
    @Published private(set) var toast: String?
    /// One-shot navigation request. The flow view clears it via `routeConsumed()`.
    @Published private(set) var pendingRoute: BuzzRoute?

    private let revenueCatRepository: RevenueCatEntitlementRepository
    private let buzzRepository: BuzzRepository
    private let blockRepository: BlockRepository
    private let authRepository: AuthRepository
    private let userRepository: UserRepository
    private let publicProfileRepository: PublicProfileRepository
    private let resolveNearestChannel: ResolveNearestBuzzChannelUseCase
    private let observeVisibleMessages: ObserveVisibleBuzzMessagesUseCase
    private let moderatorStatus: BuzzModeratorStatusDataSource

    private var entitlementTask: Task<Void, Never>?
    private var messagesTask: Task<Void, Never>?
    private var slowModeTask: Task<Void, Never>?
    private var channelLoadStarted = false

    init(dependencies: AppDependencies) {
        revenueCatRepository = dependencies.revenueCatRepository
        buzzRepository = dependencies.buzzRepository
        blockRepository = dependencies.blockRepository
        authRepository = dependencies.authRepository
        userRepository = dependencies.userRepository
        publicProfileRepository = dependencies.publicProfileRepository
        resolveNearestChannel = ResolveNearestBuzzChannelUseCase(buzzRepository: dependencies.buzzRepository)
        observeVisibleMessages = ObserveVisibleBuzzMessagesUseCase(
            buzzRepository: dependencies.buzzRepository, blockRepository: dependencies.blockRepository
        )
        moderatorStatus = dependencies.buzzModeratorStatus
        entitlementTask = Task { [weak self] in
            guard let self else { return }
            for await state in self.revenueCatRepository.observeState() {
                if Task.isCancelled { return }
                self.handleEntitlement(SubscriptionGates.gateState(for: state))
            }
        }
    }

    deinit {
        entitlementTask?.cancel()
        messagesTask?.cancel()
        slowModeTask?.cancel()
    }

    private func handleEntitlement(_ gate: GateState) {
        switch gate {
        case .loading:
            if !channelLoadStarted { uiState = .entitlementLoading }
        case .unlocked:
            if !channelLoadStarted {
                channelLoadStarted = true
                loadChannel()
            }
        case .locked:
            channelLoadStarted = false
            messagesTask?.cancel()
            slowModeTask?.cancel()
            if case .subscriptionRequired = uiState { return }
            uiState = .subscriptionRequired(isRestoring: false, errorMessage: nil)
        }
    }

    // MARK: Simple actions

    func toastShown() { toast = nil }
    func routeConsumed() { pendingRoute = nil }
    func retryLoadChannel() { loadChannel() }
    func openSubscription() { pendingRoute = .paywall }
    func openGuidelines() { pendingRoute = .guidelines }
    func dismissGuidelines() { updateContent { $0.isGuidelinesBannerDismissed = true } }
    func jumpToLatest() { updateContent { $0.newMessageIndicatorVisible = false } }

    func restoreAccess() {
        Task { [weak self] in
            guard let self else { return }
            self.uiState = .subscriptionRequired(isRestoring: true, errorMessage: nil)
            await self.revenueCatRepository.refresh()
            let stillLocked = SubscriptionGates.gateState(for: self.revenueCatRepository.state) != .unlocked
            if stillLocked, case .subscriptionRequired = self.uiState {
                self.uiState = .subscriptionRequired(
                    isRestoring: false, errorMessage: "No active LocalBuzz Pro subscription found for this account."
                )
            }
            // If Pro is now active, the entitlement observer transitions us out of this state.
        }
    }

    // MARK: Channel

    private func loadChannel() {
        uiState = .channelLoading
        Task { [weak self] in
            guard let self else { return }
            guard let uid = self.authRepository.currentUser()?.uid else {
                self.uiState = .channelError("Sign in to join The Buzz.")
                return
            }
            var homeGeo: GeoLocation?
            if case .success(let profile) = await self.userRepository.getPrivateProfile(uid: uid) { homeGeo = profile.homeGeo }
            guard let homeGeo else {
                self.uiState = .noChannelNearby
                return
            }
            switch await self.resolveNearestChannel(center: homeGeo) {
            case .success(let channel): self.startObserving(channel: channel, uid: uid)
            case .failure(let error):
                self.uiState = error == .notFound ? .noChannelNearby : .channelError(Self.errorMessage(error))
            }
        }
    }

    private func startObserving(channel: BuzzChannel, uid: String) {
        uiState = .content(BuzzContent(channel: channel, myUid: uid))

        Task { [weak self] in
            guard let self else { return }
            let isModerator = await self.moderatorStatus.isModerator(forceRefresh: false)
            self.updateContent { $0.isModerator = isModerator }
        }

        messagesTask?.cancel()
        messagesTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.observeVisibleMessages(channelId: channel.id, uid: uid) {
                if Task.isCancelled { return }
                switch result {
                case .success(let page):
                    self.updateContent {
                        $0.messages = page.messages
                        $0.connection = page.isFromCache ? .offline : .online
                    }
                    self.restartSlowModeTicker()
                    self.loadMissingAuthorProfiles(Array(Set(page.messages.map(\.authorUid))))
                case .failure(let error):
                    if error == .offline { self.updateContent { $0.connection = .offline } }
                    // Otherwise keep the last-known list rather than blanking the screen.
                }
            }
        }
    }

    /// One-shot lookups against `publicProfiles/{uid}`, only for uids not already cached.
    private func loadMissingAuthorProfiles(_ authorUids: [String]) {
        guard case .content(let content) = uiState else { return }
        let missing = authorUids.filter { content.authorProfiles[$0] == nil }
        guard !missing.isEmpty else { return }
        Task { [weak self] in
            guard let self else { return }
            for uid in missing {
                if case .success(let profile) = await self.publicProfileRepository.getPublicProfile(uid: uid) {
                    self.updateContent { $0.authorProfiles[uid] = profile }
                }
            }
        }
    }

    private func restartSlowModeTicker() {
        slowModeTask?.cancel()
        guard case .content(let content) = uiState, let uid = content.myUid else { return }
        if content.isModerator || content.channel.slowModeSeconds <= 0 {
            updateContent { $0.slowModeRemainingSeconds = 0 }
            return
        }
        // Client-computed only — see BUZZ.md §3.
        guard let lastOwn = BuzzLogic.lastOwnMessageDate(content.messages, uid: uid) else {
            updateContent { $0.slowModeRemainingSeconds = 0 }
            return
        }
        let slowModeSeconds = content.channel.slowModeSeconds
        slowModeTask = Task { [weak self] in
            while !Task.isCancelled {
                let remaining = BuzzLogic.slowModeRemaining(slowModeSeconds: slowModeSeconds, lastOwnMessageAt: lastOwn)
                self?.updateContent { $0.slowModeRemainingSeconds = remaining }
                if remaining <= 0 { break }
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
        }
    }

    // MARK: Composer

    func composerTextChanged(_ text: String) {
        updateContent { $0.composerText = String(text.prefix(BuzzMessage.maxTextLength)) }
    }

    func imageSelected(_ url: URL?) { updateContent { $0.pendingImageURL = url } }
    func clearAttachedImage() { updateContent { $0.pendingImageURL = nil } }
    func replyToMessage(_ message: BuzzMessage) { updateContent { $0.replyTarget = message; $0.editingMessageId = nil } }
    func cancelReply() { updateContent { $0.replyTarget = nil } }
    func startEdit(_ message: BuzzMessage) {
        updateContent { $0.editingMessageId = message.id; $0.composerText = message.text ?? ""; $0.replyTarget = nil }
    }
    func cancelEdit() { updateContent { $0.editingMessageId = nil; $0.composerText = "" } }

    func openThread(_ messageId: String) {
        guard case .content(let content) = uiState else { return }
        pendingRoute = .thread(channelId: content.channel.id, messageId: messageId)
    }

    func reportMessage(_ messageId: String) {
        guard case .content(let content) = uiState else { return }
        pendingRoute = .report(channelId: content.channel.id, messageId: messageId)
    }

    func copiedToClipboard() { toast = "Copied" }

    func sendOrEdit() {
        guard case .content(let content) = uiState, let uid = content.myUid else { return }
        let channelId = content.channel.id

        if let editingId = content.editingMessageId {
            let text = content.composerText.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !text.isEmpty else { return }
            updateContent { $0.isSending = true }
            Task { [weak self] in
                guard let self else { return }
                switch await self.buzzRepository.editMessage(channelId: channelId, messageId: editingId, text: text) {
                case .success: self.updateContent { $0.isSending = false; $0.editingMessageId = nil; $0.composerText = "" }
                case .failure:
                    self.updateContent { $0.isSending = false }
                    self.toast = "Couldn't save your edit. Try again."
                }
            }
            return
        }

        guard content.canSend else { return }
        updateContent { $0.isSending = true; $0.isUploadingImage = $0.pendingImageURL != nil }
        let trimmed = content.composerText.trimmingCharacters(in: .whitespacesAndNewlines)
        Task { [weak self] in
            guard let self else { return }
            let result = await self.buzzRepository.sendMessageWithOptionalImage(
                channelId: channelId, authorUid: uid, text: trimmed.isEmpty ? nil : trimmed,
                localImageURL: content.pendingImageURL, replyToMessageId: content.replyTarget?.id, onUploadProgress: { _ in }
            )
            switch result {
            case .success(let messageId):
                self.updateContent {
                    $0.isSending = false; $0.isUploadingImage = false; $0.composerText = ""
                    $0.pendingImageURL = nil; $0.replyTarget = nil
                    $0.pendingModerationMessageIds.insert(messageId)
                }
                self.requestModerationCheck(channelId: channelId, messageId: messageId)
            case .failure:
                self.updateContent { $0.isSending = false; $0.isUploadingImage = false }
                self.toast = "Couldn't send your message. Try again."
            }
        }
    }

    private func requestModerationCheck(channelId: String, messageId: String) {
        Task { [weak self] in
            guard let self else { return }
            let result = await self.buzzRepository.requestModerationCheck(channelId: channelId, messageId: messageId)
            self.updateContent { $0.pendingModerationMessageIds.remove(messageId) }
            if case .success(let check) = result, check.status == .hidden {
                let reason = check.rejectionReason ?? "This message was hidden by automated moderation."
                self.updateContent { $0.lastRejection = BuzzRejectionNotice(messageId: messageId, reason: reason) }
                self.toast = reason
            }
            // A failure (backendUnavailable — expected, BUZZ.md §4) is silently non-fatal.
        }
    }

    // MARK: Message actions

    func deleteMessage(_ messageId: String) {
        guard case .content(let content) = uiState else { return }
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await self.buzzRepository.softDeleteMessage(channelId: content.channel.id, messageId: messageId) {
                self.toast = "Couldn't delete that message. Try again."
            }
        }
    }

    func blockAuthor(_ uid: String) {
        guard case .content(let content) = uiState, let myUid = content.myUid else { return }
        Task { [weak self] in
            guard let self else { return }
            switch await self.blockRepository.blockUser(uid: myUid, blockedUid: uid) {
            case .success: self.toast = "Blocked. You won't see their messages anymore."
            case .failure: self.toast = "Couldn't block that user. Try again."
            }
        }
    }

    /// Always sets (overwrites) the caller's reaction, as Android does — it never calls `removeReaction`.
    func toggleReaction(messageId: String, emoji: BuzzReactionEmoji) {
        guard case .content(let content) = uiState, let uid = content.myUid else { return }
        Task { [weak self] in
            guard let self else { return }
            let result = await self.buzzRepository.setReaction(channelId: content.channel.id, messageId: messageId, uid: uid, emoji: emoji)
            // permissionDenied is expected until the rules change ships (BUZZ.md §2) — stay quiet.
            if case .failure(let error) = result, error != .permissionDenied {
                self.toast = "Couldn't react to that message right now."
            }
        }
    }

    func removeReaction(messageId: String) {
        guard case .content(let content) = uiState, let uid = content.myUid else { return }
        Task { [weak self] in
            _ = await self?.buzzRepository.removeReaction(channelId: content.channel.id, messageId: messageId, uid: uid)
        }
    }

    /// Live per-message reaction tallies for a bubble.
    func reactionsStream(messageId: String) -> AsyncStream<[BuzzReactionSummary]>? {
        guard case .content(let content) = uiState else { return nil }
        let myUid = content.myUid
        let source = buzzRepository.observeReactions(channelId: content.channel.id, messageId: messageId)
        return AsyncStream { continuation in
            let task = Task {
                for await result in source {
                    if case .success(let reactions) = result { continuation.yield(reactions.summarize(myUid: myUid)) } else { continuation.yield([]) }
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }

    func loadOlderMessages() {
        guard case .content(let content) = uiState,
              let oldest = content.messages.first?.createdAt,
              !content.isLoadingOlderMessages, content.hasMoreOlderMessages else { return }
        updateContent { $0.isLoadingOlderMessages = true }
        Task { [weak self] in
            guard let self else { return }
            switch await self.buzzRepository.getOlderMessages(channelId: content.channel.id, beforeCreatedAt: oldest) {
            case .success(let older):
                self.updateContent {
                    $0.isLoadingOlderMessages = false
                    $0.hasMoreOlderMessages = !older.isEmpty
                    $0.messages = older + $0.messages
                }
            case .failure: self.updateContent { $0.isLoadingOlderMessages = false }
            }
        }
    }

    // MARK: Moderator

    func moderatorHide(_ id: String) { setModerationStatus(id, .hidden) }
    func moderatorRemove(_ id: String) { setModerationStatus(id, .removed) }
    func moderatorRestore(_ id: String) { setModerationStatus(id, .approved) }
    func moderatorEscalate(_ id: String) { addModerationLabel(id, "escalated") }
    func moderatorRecommendSuspension(_ id: String) { addModerationLabel(id, "suspend_recommended") }

    private func setModerationStatus(_ messageId: String, _ status: ModerationStatus) {
        guard case .content(let content) = uiState, content.isModerator else { return }
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await self.buzzRepository.setModerationStatus(channelId: content.channel.id, messageId: messageId, status: status) {
                self.toast = "Couldn't update that message."
            }
        }
    }

    private func addModerationLabel(_ messageId: String, _ label: String) {
        guard case .content(let content) = uiState, content.isModerator else { return }
        Task { [weak self] in
            guard let self else { return }
            switch await self.buzzRepository.addModerationLabel(channelId: content.channel.id, messageId: messageId, label: label) {
            case .success: self.toast = "Flagged for admin review."
            case .failure: self.toast = "Couldn't flag that message."
            }
        }
    }

    // MARK: Helpers

    private func updateContent(_ transform: (inout BuzzContent) -> Void) {
        guard case .content(var content) = uiState else { return }
        transform(&content)
        uiState = .content(content)
    }

    static func errorMessage(_ error: DomainError) -> String {
        switch error {
        case .offline: return "You're offline. Connect to load The Buzz."
        case .backendUnavailable: return "The Buzz isn't available right now."
        default: return "Couldn't load The Buzz. Try again."
        }
    }
}
