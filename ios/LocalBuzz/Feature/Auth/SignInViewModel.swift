import Foundation

/// Mirrors Android's `SignInUiState`/`SignInViewModel` (`feature/auth/SignInScreen.kt`
/// + `SignInViewModel.kt`), collapsed into one `@MainActor` `ObservableObject`
/// per SwiftUI convention (no separate ui-state struct + reducer needed —
/// `@Published` properties play that role directly).
@MainActor
final class SignInViewModel: ObservableObject {
    @Published var email: String = ""
    @Published var password: String = ""
    @Published var isSubmitting = false
    @Published var isGoogleSignInInProgress = false
    @Published var isAppleSignInInProgress = false
    @Published var didSignIn = false
    @Published var errorMessage: String?

    var canSubmit: Bool { !email.isEmpty && !password.isEmpty && !isSubmitting }

    private let authRepository: AuthRepository
    private let userRepository: UserRepository

    init(authRepository: AuthRepository, userRepository: UserRepository) {
        self.authRepository = authRepository
        self.userRepository = userRepository
    }

    func emailChanged(_ value: String) {
        email = value
        errorMessage = nil
    }

    func passwordChanged(_ value: String) {
        password = value
    }

    func submit() {
        let trimmedEmail = email.trimmingCharacters(in: .whitespaces)
        guard AuthValidation.isValidEmail(trimmedEmail) else {
            errorMessage = "Enter a valid email address."
            return
        }
        Task {
            isSubmitting = true
            let result = await authRepository.signInWithEmail(email: trimmedEmail, password: password)
            isSubmitting = false
            switch result {
            case .success:
                didSignIn = true
            case let .failure(error):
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
                // Idempotent — safe even if this Google identity already has
                // a fully-provisioned account (the common case here).
                _ = await userRepository.provisionUserIfMissing(displayName: user.displayName)
                isGoogleSignInInProgress = false
                didSignIn = true
            case let .failure(error):
                isGoogleSignInInProgress = false
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func appleSignInStarted() {
        isAppleSignInInProgress = true
    }

    func appleSignInCancelled() {
        isAppleSignInInProgress = false
    }

    func appleSignInFailed(_ message: String?) {
        isAppleSignInInProgress = false
        errorMessage = "Couldn't sign in with Apple. Try again."
    }

    func appleSignInSucceeded(identityToken: String, nonce: String, fullName: String?) {
        Task {
            let result = await authRepository.signInWithApple(identityToken: identityToken, nonce: nonce, fullName: fullName)
            switch result {
            case let .success(user):
                _ = await userRepository.provisionUserIfMissing(displayName: fullName ?? user.displayName)
                isAppleSignInInProgress = false
                didSignIn = true
            case let .failure(error):
                isAppleSignInInProgress = false
                errorMessage = error.toAuthErrorMessage()
            }
        }
    }

    func errorMessageShown() {
        errorMessage = nil
    }
}
