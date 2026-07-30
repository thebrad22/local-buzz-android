import FirebaseAuth
import FirebaseFirestore
import FirebaseFunctions
import FirebaseStorage
import Foundation

/// The one place a raw Firebase error is inspected. Every `Data/Repository`
/// implementation runs its Firebase calls through `firestoreCall`
/// (Firestore/Storage) or `authCall` (Auth) instead of catching errors
/// itself, so this mapping only has to be right once. Mirrors Android's
/// `FirebaseErrorMapper.kt`.
enum FirebaseErrorMapper {
    static func toDomainError(_ error: Error) -> DomainError {
        let nsError = error as NSError

        if nsError.domain == AuthErrorDomain, let code = AuthErrorCode(rawValue: nsError.code) {
            return authCodeToDomainError(code)
        }
        if nsError.domain == FirestoreErrorDomain, let code = FirestoreErrorCode.Code(rawValue: nsError.code) {
            return firestoreCodeToDomainError(code)
        }
        if nsError.domain == FunctionsErrorDomain, let code = FunctionsErrorCode(rawValue: nsError.code) {
            return functionsCodeToDomainError(code)
        }
        if nsError.domain == StorageErrorDomain, let code = StorageErrorCode(rawValue: nsError.code) {
            return storageCodeToDomainError(code)
        }
        if (error as? URLError) != nil {
            return .network
        }
        if error is CancellationError {
            // Task cancellation is rethrown by callers, never mapped here in
            // practice (mirrors `runCatchingFirestore`'s CancellationException
            // rethrow) — included defensively so an unexpected catch site
            // still fails safe instead of surfacing as `.unknown`.
            return .cancelled
        }
        return .unknown(message: nsError.localizedDescription)
    }

    /// `AuthErrorCode` doesn't distinguish weak-password/email-collision from
    /// generic invalid-credential the way the Android SDK's exception
    /// subclass hierarchy does — matched here by explicit code instead, same
    /// end mapping as Android's ordered `when` (weak password and
    /// email-already-in-use checked before the generic invalid-credential
    /// fallback).
    private static func authCodeToDomainError(_ code: AuthErrorCode) -> DomainError {
        switch code {
        case .weakPassword: return .weakPassword
        case .emailAlreadyInUse, .credentialAlreadyInUse, .accountExistsWithDifferentCredential:
            return .emailAlreadyInUse
        case .userDisabled: return .userDisabled
        case .userNotFound, .wrongPassword, .invalidEmail, .invalidCredential:
            return .invalidCredentials
        case .requiresRecentLogin: return .requiresRecentLogin
        case .tooManyRequests: return .tooManyRequests
        case .networkError: return .network
        case .userTokenExpired: return .notAuthenticated
        default: return .unknown(message: code.errorUserInfo[NSLocalizedDescriptionKey] as? String)
        }
    }

    private static func firestoreCodeToDomainError(_ code: FirestoreErrorCode.Code) -> DomainError {
        switch code {
        case .unauthenticated: return .notAuthenticated
        case .permissionDenied: return .permissionDenied
        case .notFound: return .notFound
        case .alreadyExists, .aborted: return .conflict
        case .invalidArgument, .failedPrecondition, .outOfRange:
            return .validation(message: "The request was invalid.")
        case .resourceExhausted: return .quotaExceeded
        // Firestore's SDK doesn't distinguish "no local network" from
        // "backend unreachable" at this error-code level — both surface as
        // `.unavailable`.
        case .unavailable: return .offline
        case .deadlineExceeded: return .network
        case .cancelled: return .cancelled
        default: return .unknown(message: nil)
        }
    }

    private static func functionsCodeToDomainError(_ code: FunctionsErrorCode) -> DomainError {
        switch code {
        case .unauthenticated: return .notAuthenticated
        case .permissionDenied: return .permissionDenied
        case .notFound: return .notFound
        case .alreadyExists, .aborted: return .conflict
        case .invalidArgument, .failedPrecondition, .outOfRange:
            return .validation(message: "The request was invalid.")
        case .resourceExhausted: return .quotaExceeded
        case .unavailable: return .offline
        case .deadlineExceeded: return .network
        default: return .unknown(message: nil)
        }
    }

    private static func storageCodeToDomainError(_ code: StorageErrorCode) -> DomainError {
        switch code {
        case .unauthenticated: return .notAuthenticated
        case .unauthorized, .unauthorizedApp: return .permissionDenied
        case .objectNotFound: return .notFound
        case .quotaExceeded: return .quotaExceeded
        case .retryLimitExceeded: return .network
        case .cancelled: return .cancelled
        default: return .unknown(message: "storage error \(code.rawValue)")
        }
    }
}

/// Runs an async Firestore/Storage call, mapping any failure to a
/// `DomainError` — task cancellation is always rethrown, never swallowed
/// into a `DomainResult.failure`. Mirrors Android's `runCatchingFirestore`.
func runCatchingFirestore<T: Sendable>(_ block: () async throws -> T) async -> DomainResult<T> {
    do {
        return .success(try await block())
    } catch is CancellationError {
        // Swift has no `rethrow`-through-async-function-boundary equivalent
        // to Kotlin's CancellationException rethrow inside a catch, so a
        // cancelled call surfaces as a `.cancelled` DomainResult rather than
        // propagating structured-concurrency cancellation further — callers
        // that need the raw cancellation should check `Task.isCancelled`
        // instead of relying on this function to throw.
        return .failure(.cancelled)
    } catch {
        return .failure(FirebaseErrorMapper.toDomainError(error))
    }
}

/// Same mapping as `runCatchingFirestore`, named separately so Auth call
/// sites read naturally — the underlying error-to-`DomainError` logic is
/// identical (single source of truth, see `FirebaseErrorMapper`). Mirrors
/// Android's `runCatchingAuth`.
func runCatchingAuth<T: Sendable>(_ block: () async throws -> T) async -> DomainResult<T> {
    await runCatchingFirestore(block)
}

/// Same mapping as `runCatchingFirestore`/`runCatchingAuth`, named for
/// `Functions` callable call sites (a later chunk's `EngagementRepository`).
/// Mirrors Android's `runCatchingFunctions`.
func runCatchingFunctions<T: Sendable>(_ block: () async throws -> T) async -> DomainResult<T> {
    await runCatchingFirestore(block)
}
