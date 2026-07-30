import Foundation

/// Never polls Firebase automatically (`APP_SPEC.md`: "do not continuously
/// poll without limits") — verification is only ever checked when the user
/// taps "I have verified", which reloads the Firebase user and trusts only
/// the fresh `isEmailVerified` value. Mirrors Android's
/// `VerifyEmailUiState`/`VerifyEmailViewModel`.
@MainActor
final class VerifyEmailViewModel: ObservableObject {
    @Published var email: String?
    @Published var isVerified = false
    @Published var didSignOut = false
    @Published var isSendingVerification = false
    @Published var isCheckingVerification = false
    @Published var resendCooldownSeconds = 0
    @Published var infoMessage: String?
    @Published var errorMessage: String?

    var canResend: Bool { !isSendingVerification && resendCooldownSeconds <= 0 }

    private let authRepository: AuthRepository
    private let sessionCoordinator: SessionCoordinator
    private static let resendCooldownSeconds = 60

    init(authRepository: AuthRepository, sessionCoordinator: SessionCoordinator) {
        self.authRepository = authRepository
        self.sessionCoordinator = sessionCoordinator
        self.email = authRepository.currentUser()?.email
    }

    func resend() {
        guard canResend else { return }
        Task {
            isSendingVerification = true
            let result = await authRepository.sendEmailVerification()
            switch result {
            case .success:
                isSendingVerification = false
                infoMessage = "Verification email sent."
                startCooldown()
            case let .failure(error):
                isSendingVerification = false
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    private func startCooldown() {
        Task {
            for remaining in stride(from: Self.resendCooldownSeconds, through: 1, by: -1) {
                resendCooldownSeconds = remaining
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
            resendCooldownSeconds = 0
        }
    }

    func checkVerification() {
        Task {
            isCheckingVerification = true
            let result = await authRepository.reloadCurrentUser()
            switch result {
            case let .success(user):
                isCheckingVerification = false
                isVerified = user.isEmailVerified
                infoMessage = user.isEmailVerified ? nil : "Not verified yet — check your inbox."
            case let .failure(error):
                isCheckingVerification = false
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func signOut() {
        Task {
            await sessionCoordinator.signOut()
            didSignOut = true
        }
    }

    func messageShown() {
        infoMessage = nil
        errorMessage = nil
    }
}
