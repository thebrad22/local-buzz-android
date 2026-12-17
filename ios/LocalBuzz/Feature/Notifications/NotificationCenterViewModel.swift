import Foundation

/// Pure overlay logic for the feed: client-side "dismiss" and "mark unread"
/// (the rules forbid client deletes / un-reads, so Android keeps both
/// session-local too).
enum NotificationFeedLogic {
    static func visible(_ items: [AppNotification], dismissedIds: Set<String>) -> [AppNotification] {
        items.filter { !dismissedIds.contains($0.id) }
    }

    static func isUnread(_ item: AppNotification, locallyMarkedUnreadIds: Set<String>) -> Bool {
        item.isUnread || locallyMarkedUnreadIds.contains(item.id)
    }

    static func hasUnread(_ items: [AppNotification], locallyMarkedUnreadIds: Set<String>) -> Bool {
        items.contains { isUnread($0, locallyMarkedUnreadIds: locallyMarkedUnreadIds) }
    }

    /// More may exist when the last fetch filled the requested limit.
    static func canLoadMore(lastFetchSize: Int, limit: Int) -> Bool { lastFetchSize >= limit }
}

struct NotificationCenterUiState: Equatable {
    var isLoading = true
    var isSignedIn = true
    var errorMessage: String?
    var items: [AppNotification] = []
    var locallyMarkedUnreadIds: Set<String> = []
    var dismissedIds: Set<String> = []
    var canLoadMore = false
    var isLoadingMore = false
    var transientMessage: String?

    var visibleItems: [AppNotification] { NotificationFeedLogic.visible(items, dismissedIds: dismissedIds) }
    var hasUnread: Bool { NotificationFeedLogic.hasUnread(visibleItems, locallyMarkedUnreadIds: locallyMarkedUnreadIds) }
    func isUnread(_ item: AppNotification) -> Bool {
        NotificationFeedLogic.isUnread(item, locallyMarkedUnreadIds: locallyMarkedUnreadIds)
    }
}

/// Mirrors Android's `NotificationCenterViewModel`.
@MainActor
final class NotificationCenterViewModel: ObservableObject {
    static let initialLimit = 20
    static let loadMoreStep = 20

    @Published private(set) var uiState = NotificationCenterUiState()

    private let notificationRepository: NotificationRepository
    private let uid: String?
    private var limit = NotificationCenterViewModel.initialLimit
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        notificationRepository = dependencies.notificationRepository
        uid = dependencies.authRepository.currentUser()?.uid
        start()
    }

    deinit { observeTask?.cancel() }

    func retry() {
        limit = Self.initialLimit
        uiState.isLoading = true
        uiState.errorMessage = nil
        start()
    }

    func loadMore() {
        guard uiState.canLoadMore, !uiState.isLoadingMore else { return }
        limit += Self.loadMoreStep
        uiState.isLoadingMore = true
        start()
    }

    private func start() {
        observeTask?.cancel()
        guard let uid else {
            uiState.isLoading = false
            uiState.isSignedIn = false
            return
        }
        let currentLimit = limit
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.notificationRepository.observeNotifications(uid: uid, limit: currentLimit) {
                if Task.isCancelled { return }
                switch result {
                case .success(let items):
                    self.uiState.items = items
                    self.uiState.isLoading = false
                    self.uiState.isLoadingMore = false
                    self.uiState.errorMessage = nil
                    self.uiState.canLoadMore = NotificationFeedLogic.canLoadMore(lastFetchSize: items.count, limit: currentLimit)
                case .failure:
                    self.uiState.isLoading = false
                    self.uiState.isLoadingMore = false
                    self.uiState.errorMessage = "Couldn't load your notifications."
                }
            }
        }
    }

    func markRead(_ id: String) {
        uiState.locallyMarkedUnreadIds.remove(id)
        guard let uid, let item = uiState.items.first(where: { $0.id == id }), item.isUnread else { return }
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await self.notificationRepository.markNotificationRead(uid: uid, notificationId: id) {
                self.uiState.transientMessage = "Couldn't update — try again."
            }
        }
    }

    func markUnread(_ id: String) {
        uiState.locallyMarkedUnreadIds.insert(id)
    }

    func dismiss(_ id: String) {
        uiState.dismissedIds.insert(id)
    }

    func markAllRead() {
        guard let uid else { return }
        let unreadIds = uiState.visibleItems.filter { $0.isUnread }.map(\.id)
        uiState.locallyMarkedUnreadIds.removeAll()
        guard !unreadIds.isEmpty else { return }
        Task { [weak self] in
            guard let self else { return }
            let repository = self.notificationRepository
            let failed = await withTaskGroup(of: Bool.self) { group -> Bool in
                for id in unreadIds {
                    group.addTask {
                        if case .failure = await repository.markNotificationRead(uid: uid, notificationId: id) { return true }
                        return false
                    }
                }
                var anyFailed = false
                for await didFail in group where didFail { anyFailed = true }
                return anyFailed
            }
            if failed { self.uiState.transientMessage = "Some notifications couldn't be updated." }
        }
    }

    func transientMessageShown() { uiState.transientMessage = nil }
}
