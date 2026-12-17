import Foundation

struct BuzzThreadUiState: Equatable {
    var isLoading = true
    var rootMessage: BuzzMessage?
    var replies: [BuzzMessage] = []
    var replyText = ""
    var isSending = false
    var myUid: String?
    var errorMessage: String?

    var canSend: Bool {
        !isSending && !replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && replyText.count <= BuzzMessage.maxTextLength
    }
}

/// A root message plus its direct replies — deliberately a one-shot load, not
/// a live listener. Mirrors Android's `BuzzThreadViewModel`.
@MainActor
final class BuzzThreadViewModel: ObservableObject {
    @Published private(set) var uiState: BuzzThreadUiState

    private let channelId: String
    private let messageId: String
    private let buzzRepository: BuzzRepository

    init(channelId: String, messageId: String, dependencies: AppDependencies) {
        self.channelId = channelId
        self.messageId = messageId
        buzzRepository = dependencies.buzzRepository
        uiState = BuzzThreadUiState(myUid: dependencies.authRepository.currentUser()?.uid)
        load()
    }

    func retry() { load() }

    func onReplyTextChanged(_ text: String) {
        uiState.replyText = String(text.prefix(BuzzMessage.maxTextLength))
    }

    func sendReply() {
        let current = uiState
        guard let uid = current.myUid, current.canSend else { return }
        uiState.isSending = true
        Task { [weak self] in
            guard let self else { return }
            let result = await self.buzzRepository.sendMessage(
                channelId: self.channelId, authorUid: uid,
                text: current.replyText.trimmingCharacters(in: .whitespacesAndNewlines), imageUrl: nil, replyToMessageId: self.messageId
            )
            switch result {
            case .success:
                self.uiState.isSending = false
                self.uiState.replyText = ""
                self.load()
            case .failure:
                self.uiState.isSending = false
                self.uiState.errorMessage = "Couldn't send your reply. Try again."
            }
        }
    }

    private func load() {
        uiState.isLoading = true
        uiState.errorMessage = nil
        Task { [weak self] in
            guard let self else { return }
            async let root = self.buzzRepository.getMessage(channelId: self.channelId, messageId: self.messageId)
            async let replies = self.buzzRepository.getReplies(channelId: self.channelId, rootMessageId: self.messageId)
            let (rootResult, repliesResult) = await (root, replies)
            if case .success(let rootMessage) = rootResult, case .success(let list) = repliesResult {
                self.uiState.isLoading = false
                self.uiState.rootMessage = rootMessage
                self.uiState.replies = list
            } else {
                self.uiState.isLoading = false
                self.uiState.errorMessage = "Couldn't load this thread."
            }
        }
    }
}
