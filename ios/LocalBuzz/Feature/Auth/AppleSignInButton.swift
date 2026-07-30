import SwiftUI

/// "Continue with Apple" — the one pre-approved UI addition beyond Android's
/// screens (`IOS_BUILD_PLAN.md`'s parity requirement, deviation 1). Placed
/// only on Welcome and Sign In, directly alongside `GoogleSignInButton`
/// (never on Create Account, and never restyled into a broader redesign),
/// per `IOS_CHUNK_STEPS.md` Chunk 4 step 4. Styled with the same
/// `SecondaryButton` component as Google's button for visual consistency.
struct AppleSignInButton: View {
    let onStarted: () -> Void
    let onSucceeded: (_ identityToken: String, _ nonce: String, _ fullName: String?) -> Void
    let onCancelled: () -> Void
    let onFailed: (_ message: String?) -> Void
    var enabled: Bool = true

    var body: some View {
        SecondaryButton(
            text: "Continue with Apple",
            onClick: {
                onStarted()
                Task {
                    switch await AppleSignInController().signIn() {
                    case let .success(identityToken, nonce, fullName):
                        onSucceeded(identityToken, nonce, fullName)
                    case .cancelled:
                        onCancelled()
                    case let .error(message):
                        onFailed(message)
                    }
                }
            },
            enabled: enabled,
            icon: "apple.logo"
        )
    }
}

#Preview {
    AppleSignInButton(onStarted: {}, onSucceeded: { _, _, _ in }, onCancelled: {}, onFailed: { _ in })
        .padding()
}
