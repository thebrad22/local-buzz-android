import Foundation

struct DataExportUiState {
    var isLoading = true
    var isRequesting = false
    var pendingDeleteRequestId: String?
    var requests: [DataExportRequest] = []
    var requestIdResolvingDownload: String?
    var downloadUrlToOpen: String?
    var errorMessage: String?

    var latestRequest: DataExportRequest? { requests.first }
    /// Android disables "Request export" while the latest is REQUESTED/PROCESSING.
    var canRequestExport: Bool {
        guard let status = latestRequest?.status else { return true }
        return status != .requested && status != .processing
    }
}

/// Mirrors Android's `DataExportViewModel`.
@MainActor
final class DataExportViewModel: ObservableObject {
    @Published private(set) var uiState = DataExportUiState()
    private let uid: String?
    private let repository: DataExportRepository
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        uid = dependencies.authRepository.currentUser()?.uid
        repository = dependencies.dataExportRepository
    }

    deinit { observeTask?.cancel() }

    func start() {
        guard observeTask == nil else { return }
        guard let uid else {
            uiState.isLoading = false
            uiState.errorMessage = "Not signed in."
            return
        }
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.repository.observeExportRequests(uid: uid) {
                switch result {
                case let .success(requests):
                    self.uiState.isLoading = false
                    self.uiState.requests = requests
                    self.uiState.errorMessage = nil
                case .failure:
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = "Couldn't load your export history."
                }
            }
        }
    }

    func requestExport() {
        guard let uid else { return }
        uiState.isRequesting = true
        Task { [weak self] in
            guard let self else { return }
            let result = await self.repository.requestExport(uid: uid)
            self.uiState.isRequesting = false
            if case .failure = result { self.uiState.errorMessage = "Couldn't request an export — try again." }
            else { self.uiState.errorMessage = nil }
        }
    }

    func download(_ requestId: String) {
        uiState.requestIdResolvingDownload = requestId
        Task { [weak self] in
            guard let self else { return }
            switch await self.repository.getDownloadUrl(requestId: requestId) {
            case let .success(url):
                self.uiState.requestIdResolvingDownload = nil
                self.uiState.downloadUrlToOpen = url
            case .failure:
                self.uiState.requestIdResolvingDownload = nil
                self.uiState.errorMessage = "Couldn't generate a download link."
            }
        }
    }

    func downloadUrlOpened() { uiState.downloadUrlToOpen = nil }
    func requestDelete(_ id: String) { uiState.pendingDeleteRequestId = id }
    func dismissDelete() { uiState.pendingDeleteRequestId = nil }
    func errorShown() { uiState.errorMessage = nil }

    func confirmDelete() {
        guard let id = uiState.pendingDeleteRequestId else { return }
        uiState.pendingDeleteRequestId = nil
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await self.repository.deleteExportRecord(requestId: id) {
                self.uiState.errorMessage = "Couldn't delete this export — try again."
            }
        }
    }
}
