import SwiftUI

/// Shared "Continue with Google" control for Sign In and Create Account.
/// Only ever reports a fully-resolved `GoogleSignInResult` outward — callers
/// never see a `GIDSignIn` type. Mirrors Android's `GoogleSignInButton.kt`,
/// styled with the ported `SecondaryButton` for exact visual parity.
struct GoogleSignInButton: View {
    let onStarted: () -> Void
    let onSucceeded: (_ idToken: String) -> Void
    let onCancelled: () -> Void
    let onUnavailable: () -> Void
    let onFailed: (_ message: String?) -> Void
    var enabled: Bool = true

    var body: some View {
        SecondaryButton(
            text: "Continue with Google",
            onClick: {
                onStarted()
                Task {
                    switch await GoogleSignInController().signIn() {
                    case let .success(idToken): onSucceeded(idToken)
                    case .cancelled: onCancelled()
                    case .notAvailable: onUnavailable()
                    case let .error(message): onFailed(message)
                    }
                }
            },
            enabled: enabled,
            icon: "person.crop.circle"
        )
    }
}

#Preview {
    GoogleSignInButton(onStarted: {}, onSucceeded: { _ in }, onCancelled: {}, onUnavailable: {}, onFailed: { _ in })
        .padding()
}
