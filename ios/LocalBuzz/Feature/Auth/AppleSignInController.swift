import AuthenticationServices
import CryptoKit
import Foundation
import UIKit

/// Sign in with Apple — the one pre-approved iOS-only addition
/// (`IOS_BUILD_PLAN.md`'s parity requirement, deviation 1). Apple requires
/// offering this whenever another third-party sign-in (Google) is present;
/// Android has no equivalent, so there is no Kotlin source to port here —
/// this file is entirely new, wired against `AuthRepository.signInWithApple`
/// (already declared by Chunk 3a).
///
/// Generates and SHA256-hashes a nonce per Apple's replay-protection
/// requirement, and surfaces the same `Cancelled`/`NotAvailable`/`Error`
/// shape as `GoogleSignInResult` so `SignInViewModel`/`CreateAccountViewModel`
/// can treat both providers uniformly.
enum AppleSignInResult {
    case success(identityToken: String, nonce: String, fullName: String?)
    case cancelled
    case error(message: String?)
}

@MainActor
final class AppleSignInController: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    private var continuation: CheckedContinuation<AppleSignInResult, Never>?
    private var currentNonce: String?

    func signIn() async -> AppleSignInResult {
        await withCheckedContinuation { continuation in
            self.continuation = continuation

            let rawNonce = Self.randomNonceString()
            currentNonce = rawNonce

            let request = ASAuthorizationAppleIDProvider().createRequest()
            request.requestedScopes = [.fullName, .email]
            request.nonce = Self.sha256(rawNonce)

            let controller = ASAuthorizationController(authorizationRequests: [request])
            controller.delegate = self
            controller.presentationContextProvider = self
            controller.performRequests()
        }
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
        guard let credential = authorization.credential as? ASAuthorizationAppleIDCredential else {
            resume(.error(message: "Unexpected Apple credential type."))
            return
        }
        guard let tokenData = credential.identityToken, let identityToken = String(data: tokenData, encoding: .utf8) else {
            resume(.error(message: "Couldn't read the Apple credential."))
            return
        }
        guard let nonce = currentNonce else {
            resume(.error(message: "Missing sign-in nonce."))
            return
        }
        let fullName = [credential.fullName?.givenName, credential.fullName?.familyName]
            .compactMap { $0 }
            .joined(separator: " ")
            .trimmingCharacters(in: .whitespaces)
        resume(.success(identityToken: identityToken, nonce: nonce, fullName: fullName.isEmpty ? nil : fullName))
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        let nsError = error as NSError
        if nsError.domain == ASAuthorizationError.errorDomain, nsError.code == ASAuthorizationError.canceled.rawValue {
            resume(.cancelled)
        } else {
            resume(.error(message: error.localizedDescription))
        }
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap { $0.windows }
            .first(where: { $0.isKeyWindow }) ?? ASPresentationAnchor()
    }

    private func resume(_ result: AppleSignInResult) {
        continuation?.resume(returning: result)
        continuation = nil
    }

    // MARK: - Nonce generation (Apple's replay-protection requirement)

    private static func randomNonceString(length: Int = 32) -> String {
        let charset: [Character] = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._")
        var result = ""
        var remainingLength = length
        while remainingLength > 0 {
            var randoms = [UInt8](repeating: 0, count: 16)
            let status = SecRandomCopyBytes(kSecRandomDefault, randoms.count, &randoms)
            precondition(status == errSecSuccess, "Unable to generate nonce.")
            for random in randoms where remainingLength > 0 {
                if random < charset.count {
                    result.append(charset[Int(random)])
                    remainingLength -= 1
                }
            }
        }
        return result
    }

    private static func sha256(_ input: String) -> String {
        let hashed = SHA256.hash(data: Data(input.utf8))
        return hashed.map { String(format: "%02x", $0) }.joined()
    }
}
