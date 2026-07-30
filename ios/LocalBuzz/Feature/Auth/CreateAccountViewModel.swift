import Foundation

/// Mirrors Android's `CreateAccountUiState`/`CreateAccountViewModel`
/// (`feature/auth/CreateAccountScreen.kt` + `CreateAccountViewModel.kt`).
@MainActor
final class CreateAccountViewModel: ObservableObject {
    @Published var displayName: String = ""
    @Published var email: String = ""
    @Published var password: String = ""
    @Published var confirmPassword: String = ""
    @Published var isSubmitting = false
    @Published var isGoogleSignInInProgress = false
    @Published var didRegister = false
    @Published var errorMessage: String?

    var passwordsMatch: Bool { confirmPassword.isEmpty || password == confirmPassword }

    var canSubmit: Bool {
        !displayName.isEmpty && !email.isEmpty && !password.isEmpty && !confirmPassword.isEmpty && !isSubmitting
    }

    private let authRepository: AuthRepository
    private let userRepository: UserRepository

    init(authRepository: AuthRepository, userRepository: UserRepository) {
        self.authRepository = authRepository
        self.userRepository = userRepository
    }

    func displayNameChanged(_ value: String) {
        displayName = value
        errorMessage = nil
    }

    func emailChanged(_ value: String) {
        email = value
        errorMessage = nil
    }

    func passwordChanged(_ value: String) {
        password = value
    }

    func confirmPasswordChanged(_ value: String) {
        confirmPassword = value
    }

    func submit() {
        let trimmedName = displayName.trimmingCharacters(in: .whitespaces)
        let trimmedEmail = email.trimmingCharacters(in: .whitespaces)

        let validationError: String? = {
            if !AuthValidation.isValidDisplayName(trimmedName) {
                return "Enter a name up to \(AuthValidation.maxDisplayNameLength) characters."
            }
            if !AuthValidation.isValidEmail(trimmedEmail) {
                return "Enter a valid email address."
            }
            if !AuthValidation.isValidPassword(password) {
                return "Password must be at least \(AuthValidation.minPasswordLength) characters."
            }
            if !AuthValidation.passwordsMatch(password, confirmPassword) {
                return "Passwords don't match."
            }
            return nil
        }()
        if let validationError {
            errorMessage = validationError
            return
        }

        Task {
            isSubmitting = true
            let result = await authRepository.registerWithEmail(email: trimmedEmail, password: password)
            switch result {
            case .success:
                // Best-effort follow-ups — a failure here doesn't block
                // proceeding to Verify Email, which has its own Resend
                // action, and provisioning is retried defensively at
                // Onboarding's entry point (idempotent either way).
                _ = await authRepository.sendEmailVerification()
                _ = await userRepository.provisionUserIfMissing(displayName: trimmedName)
                isSubmitting = false
                didRegister = true
            case let .failure(error):
                isSubmitting = false
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func googleSignInStarted() {
        isGoogleSignInInProgress = true
    }

    func googleSignInCancelled() {
        isGoogleSignInInProgress = false
    }

    func googleSignInUnavailable() {
        isGoogleSignInInProgress = false
        errorMessage = "Google Sign-In isn't available on this device right now."
    }

    func googleSignInFailed(_ message: String?) {
        isGoogleSignInInProgress = false
        errorMessage = "Couldn't sign in with Google. Try again."
    }

    func googleSignInSucceeded(idToken: String) {
        Task {
            let result = await authRepository.signInWithGoogle(idToken: idToken)
            switch result {
            case let .success(user):
                _ = await userRepository.provisionUserIfMissing(displayName: user.displayName)
                isGoogleSignInInProgress = false
                didRegister = true
            case let .failure(error):
                isGoogleSignInInProgress = false
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func errorMessageShown() {
        errorMessage = nil
    }
}
