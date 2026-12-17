import Foundation

struct NotificationDetailUiState: Equatable {
    var isLoading = true
    var notification: AppNotification?
    var errorMessage: String?

    var destination: NotificationDestination? {
        notification.map { resolveNotificationDestination(type: $0.type, data: $0.data) }
    }

    /// "Open" is hidden for destinations that don't navigate.
    var showsOpenButton: Bool {
        guard let destination else { return false }
        return destination != .unresolvable && destination != .accountArea
    }
}

/// Mirrors Android's `NotificationDetailViewModel`.
@MainActor
final class NotificationDetailViewModel: ObservableObject {
    @Published private(set) var uiState = NotificationDetailUiState()

    private let notificationId: String
    private let uid: String?
    private let notificationRepository: NotificationRepository
    private var task: Task<Void, Never>?

    init(notificationId: String, dependencies: AppDependencies) {
        self.notificationId = notificationId
        notificationRepository = dependencies.notificationRepository
        uid = dependencies.authRepository.currentUser()?.uid
        load()
    }

    deinit { task?.cancel() }

    func load() {
        task?.cancel()
        guard let uid else {
            uiState = NotificationDetailUiState(isLoading: false, notification: nil, errorMessage: "Sign in to view this notification.")
            return
        }
        uiState = NotificationDetailUiState()
        task = Task { [weak self] in
            guard let self else { return }
            var markedRead = false
            for await result in self.notificationRepository.observeNotifications(uid: uid, limit: 50) {
                if Task.isCancelled { return }
                switch result {
                case .success(let items):
                    if let found = items.first(where: { $0.id == self.notificationId }) {
                        self.uiState = NotificationDetailUiState(isLoading: false, notification: found, errorMessage: nil)
                        if found.isUnread, !markedRead {
                            markedRead = true
                            _ = await self.notificationRepository.markNotificationRead(uid: uid, notificationId: found.id)
                        }
                    } else {
                        self.uiState = NotificationDetailUiState(isLoading: false, notification: nil, errorMessage: "This notification is no longer available.")
                    }
                case .failure:
                    self.uiState = NotificationDetailUiState(isLoading: false, notification: nil, errorMessage: "Couldn't load this notification.")
                }
            }
        }
    }
}
