import Foundation

/// Backs both the Account Status and Deletion Pending destinations —
/// observes the live account document itself (rather than trusting a value
/// passed at navigation time) so the displayed status is never stale, e.g.
/// if an admin lifts a suspension while this screen happens to be open.
/// Mirrors Android's `AccountStatusUiState`/`AccountStatusViewModel`.
@MainActor
final class AccountStatusViewModel: ObservableObject {
    @Published private(set) var status: AccountStatus = .unknown
    @Published private(set) var isLoading = true
    @Published var didSignOut = false
    @Published var errorMessage: String?

    private let userRepository: UserRepository
    private let sessionCoordinator: SessionCoordinator
    private var observationTask: Task<Void, Never>?

    init(authRepository: AuthRepository, userRepository: UserRepository, sessionCoordinator: SessionCoordinator) {
        self.userRepository = userRepository
        self.sessionCoordinator = sessionCoordinator

        guard let uid = authRepository.currentUser()?.uid else {
            isLoading = false
            return
        }
        observationTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.userRepository.observeUserAccount(uid: uid) {
                switch result {
                case let .success(account):
                    self.isLoading = false
                    self.status = account.accountStatus
                case let .failure(error):
                    self.isLoading = false
                    self.errorMessage = error.toAuthErrorMessage()
                }
            }
        }
    }

    func signOut() {
        Task {
            await sessionCoordinator.signOut()
            didSignOut = true
        }
    }

    func errorMessageShown() {
        errorMessage = nil
    }
}
