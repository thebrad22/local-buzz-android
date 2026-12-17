import Foundation

struct AccountUiState {
    var isLoading = true
    var displayName = AccountLogic.defaultDisplayName
    var photoUrl: String?
    var approximateAreaLabel: String?
    var supporterBadge = false
    var isBusinessOwner = false
    var planBadge: PlanBadge = .unknown
    var isSignOutDialogVisible = false
    var didSignOut = false
    var errorMessage: String?
}

/// Mirrors Android's `AccountViewModel`. Moderator/admin/debug flags are not
/// surfaced (Android only uses them for the debug menu, deferred).
@MainActor
final class AccountViewModel: ObservableObject {
    @Published private(set) var uiState = AccountUiState()

    private let authRepository: AuthRepository
    private let accountRepository: AccountRepository
    private let revenueCatRepository: RevenueCatEntitlementRepository
    private var planTask: Task<Void, Never>?
    private let sessionCoordinator: SessionCoordinator
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        authRepository = dependencies.authRepository
        accountRepository = dependencies.accountRepository
        revenueCatRepository = dependencies.revenueCatRepository
        sessionCoordinator = SessionCoordinator(authRepository: dependencies.authRepository, pushTokenService: dependencies.pushTokenService)
    }

    deinit { observeTask?.cancel(); planTask?.cancel() }

    func start() {
        guard observeTask == nil else { return }
        load()
    }

    func load() {
        observeTask?.cancel()
        guard let uid = authRepository.currentUser()?.uid else {
            uiState.isLoading = false
            uiState.errorMessage = "Not signed in."
            return
        }
        uiState.isLoading = true
        uiState.errorMessage = nil
        if planTask == nil {
            planTask = Task { [weak self] in
                guard let self else { return }
                for await state in self.revenueCatRepository.observeState() {
                    self.uiState.planBadge = PlanBadge.from(state: state)
                }
            }
        }
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.accountRepository.observeAccountSummary(uid: uid) {
                if Task.isCancelled { return }
                switch result {
                case let .success(summary):
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = nil
                    self.uiState.displayName = AccountLogic.displayName(summary.displayName)
                    self.uiState.photoUrl = summary.photoUrl
                    self.uiState.approximateAreaLabel = summary.approximateAreaLabel
                    self.uiState.supporterBadge = summary.supporterBadge
                    self.uiState.isBusinessOwner = summary.isBusinessOwner
                case .failure:
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = "Couldn't load your account."
                }
            }
        }
    }

    func onSignOutTapped() { uiState.isSignOutDialogVisible = true }
    func onSignOutDismissed() { uiState.isSignOutDialogVisible = false }

    func onSignOutConfirmed() {
        uiState.isSignOutDialogVisible = false
        Task { [weak self] in
            guard let self else { return }
            await self.sessionCoordinator.signOut()
            self.uiState.didSignOut = true
        }
    }
}
