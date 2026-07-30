import FirebaseCore
import Foundation
import GoogleSignIn
import UIKit

/// Wraps the Google Sign-In iOS SDK for Sign In and Create Account's
/// "Continue with Google" — the only place a `GIDSignIn`/`GIDGoogleUser` type
/// is touched; call sites only ever see `GoogleSignInResult`. Mirrors
/// Android's `GoogleSignInController`/`GoogleSignInResult` (`core/auth/GoogleSignInController.kt`),
/// with the iOS SDK's own presenting-view-controller requirement standing in
/// for Android's Credential Manager `Context`.
///
/// Unlike Android's `resolveGoogleWebClientId()` (a runtime resource lookup
/// gated on `google-services.json` being present, see `AUTH_SETUP.md` §5),
/// the OAuth client ID here is read directly off
/// `FirebaseApp.app()?.options.clientID` — the iOS SDK exposes it on
/// `FirebaseOptions` without needing a generated resource, so no equivalent
/// runtime-lookup gymnastics are needed once `GoogleService-Info.plist` is in
/// place (still `NotAvailable` if it's missing, matching Android's behavior
/// when `google-services.json` is absent).
enum GoogleSignInResult {
    case success(idToken: String)

    /// The user dismissed the system account picker — never treated as an
    /// error (`APP_SPEC.md`: "handle user cancellation without showing an error").
    case cancelled
    case notAvailable
    case error(message: String?)
}

struct GoogleSignInController {
    func signIn() async -> GoogleSignInResult {
        guard let clientID = FirebaseApp.app()?.options.clientID else {
            return .notAvailable
        }
        guard let presenter = Self.topViewController() else {
            return .error(message: "No presenting screen was available.")
        }

        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)

        do {
            let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: presenter)
            guard let idToken = result.user.idToken?.tokenString else {
                return .error(message: "Couldn't read the Google credential.")
            }
            return .success(idToken: idToken)
        } catch {
            let nsError = error as NSError
            if nsError.domain == kGIDSignInErrorDomain, nsError.code == GIDSignInError.canceled.rawValue {
                return .cancelled
            }
            return .error(message: error.localizedDescription)
        }
    }

    @MainActor
    private static func topViewController() -> UIViewController? {
        guard
            let scene = UIApplication.shared.connectedScenes.first(where: { $0.activationState == .foregroundActive }) as? UIWindowScene,
            let root = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController
        else {
            return nil
        }
        var top = root
        while let presented = top.presentedViewController {
            top = presented
        }
        return top
    }
}
