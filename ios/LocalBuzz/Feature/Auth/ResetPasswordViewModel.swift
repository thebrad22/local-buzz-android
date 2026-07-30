import Foundation

/// Firebase's `sendPasswordReset` always succeeds from the caller's point of
/// view regardless of whether the email is registered (Firebase itself
/// doesn't reveal that) — `didSend` is set on any non-validation success
/// path, never used to imply the account exists. Mirrors Android's
/// `ResetPasswordUiState`/`ResetPasswordViewModel`.
@MainActor
final class ResetPasswordViewModel: ObservableObject {
    @Published var email: String = ""
    @Published var isSubmitting = false
    @Published var didSend = false
    @Published var errorMessage: String?

    var canSubmit: Bool { !email.isEmpty && !isSubmitting && !didSend }

    private let authRepository: AuthRepository

    init(authRepository: AuthRepository) {
        self.authRepository = authRepository
    }

    func emailChanged(_ value: String) {
        email = value
        errorMessage = nil
    }

    func submit() {
        guard canSubmit else { return } // prevents rapid repeated submissions
        let trimmedEmail = email.trimmingCharacters(in: .whitespaces)
        guard AuthValidation.isValidEmail(trimmedEmail) else {
            errorMessage = "Enter a valid email address."
            return
        }
        Task {
            isSubmitting = true
            let result = await authRepository.sendPasswordReset(email: trimmedEmail)
            isSubmitting = false
            switch result {
            case .success:
                didSend = true
            case let .failure(error):
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func errorMessageShown() {
        errorMessage = nil
    }
}
