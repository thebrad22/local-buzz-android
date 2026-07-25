package com.localbuzz.app.data.mapper

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.StorageException
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.CancellationException

/**
 * The one place a raw Firebase exception is inspected. Every
 * `data/repository` implementation runs its Firebase calls through
 * [runCatchingFirestore] (Firestore/Storage) or [runCatchingAuth] (Auth)
 * instead of catching exceptions itself, so this mapping only has to be
 * right once.
 */
fun Throwable.toDomainError(): DomainError = when (this) {
    is FirebaseFirestoreException -> code.toDomainError()
    is FirebaseFunctionsException -> code.toDomainError()
    is StorageException -> errorCode.toStorageDomainError()
    // Order matters: FirebaseAuthWeakPasswordException and
    // FirebaseAuthUserCollisionException both extend
    // FirebaseAuthInvalidCredentialsException, so the more specific
    // subclasses must be checked first.
    is FirebaseAuthWeakPasswordException -> DomainError.WeakPassword
    is FirebaseAuthUserCollisionException -> DomainError.EmailAlreadyInUse
    is FirebaseAuthInvalidUserException -> this.errorCode.toAuthDomainError()
    is FirebaseAuthInvalidCredentialsException -> DomainError.InvalidCredentials
    is FirebaseTooManyRequestsException -> DomainError.TooManyRequests
    is FirebaseNetworkException -> DomainError.Offline
    is java.util.concurrent.TimeoutException -> DomainError.Network
    is IllegalArgumentException -> DomainError.Validation(message ?: "Invalid input.")
    else -> DomainError.Unknown(message)
}

/** `FirebaseAuthInvalidUserException.errorCode` is a stable string constant
 * (e.g. `"ERROR_USER_DISABLED"`, `"ERROR_USER_NOT_FOUND"`) — not exposed as
 * an enum by the SDK, so matched by string here. */
private fun String.toAuthDomainError(): DomainError = when (this) {
    "ERROR_USER_DISABLED" -> DomainError.UserDisabled
    "ERROR_USER_NOT_FOUND" -> DomainError.InvalidCredentials
    "ERROR_REQUIRES_RECENT_LOGIN" -> DomainError.RequiresRecentLogin
    else -> DomainError.InvalidCredentials
}

private fun FirebaseFunctionsException.Code.toDomainError(): DomainError = when (this) {
    FirebaseFunctionsException.Code.UNAUTHENTICATED -> DomainError.NotAuthenticated
    FirebaseFunctionsException.Code.PERMISSION_DENIED -> DomainError.PermissionDenied
    FirebaseFunctionsException.Code.NOT_FOUND -> DomainError.NotFound
    FirebaseFunctionsException.Code.ALREADY_EXISTS,
    FirebaseFunctionsException.Code.ABORTED,
    -> DomainError.Conflict
    FirebaseFunctionsException.Code.INVALID_ARGUMENT,
    FirebaseFunctionsException.Code.FAILED_PRECONDITION,
    FirebaseFunctionsException.Code.OUT_OF_RANGE,
    -> DomainError.Validation("The request was invalid.")
    FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED -> DomainError.QuotaExceeded
    FirebaseFunctionsException.Code.UNAVAILABLE -> DomainError.Offline
    FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> DomainError.Network
    FirebaseFunctionsException.Code.CANCELLED,
    FirebaseFunctionsException.Code.UNKNOWN,
    FirebaseFunctionsException.Code.UNIMPLEMENTED,
    FirebaseFunctionsException.Code.INTERNAL,
    FirebaseFunctionsException.Code.DATA_LOSS,
    FirebaseFunctionsException.Code.OK,
    -> DomainError.Unknown(name)
}

private fun Int.toStorageDomainError(): DomainError = when (this) {
    StorageException.ERROR_NOT_AUTHENTICATED -> DomainError.NotAuthenticated
    StorageException.ERROR_NOT_AUTHORIZED -> DomainError.PermissionDenied
    StorageException.ERROR_OBJECT_NOT_FOUND -> DomainError.NotFound
    StorageException.ERROR_QUOTA_EXCEEDED -> DomainError.QuotaExceeded
    StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> DomainError.Network
    StorageException.ERROR_CANCELED -> DomainError.Cancelled
    else -> DomainError.Unknown("storage error $this")
}

private fun FirebaseFirestoreException.Code.toDomainError(): DomainError = when (this) {
    FirebaseFirestoreException.Code.UNAUTHENTICATED -> DomainError.NotAuthenticated
    FirebaseFirestoreException.Code.PERMISSION_DENIED -> DomainError.PermissionDenied
    FirebaseFirestoreException.Code.NOT_FOUND -> DomainError.NotFound
    FirebaseFirestoreException.Code.ALREADY_EXISTS,
    FirebaseFirestoreException.Code.ABORTED,
    -> DomainError.Conflict
    FirebaseFirestoreException.Code.INVALID_ARGUMENT,
    FirebaseFirestoreException.Code.FAILED_PRECONDITION,
    FirebaseFirestoreException.Code.OUT_OF_RANGE,
    -> DomainError.Validation("The request was invalid.")
    FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> DomainError.QuotaExceeded
    // Firestore's SDK doesn't distinguish "no local network" from "backend
    // unreachable" at this exception level — both surface as UNAVAILABLE.
    FirebaseFirestoreException.Code.UNAVAILABLE -> DomainError.Offline
    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> DomainError.Network
    FirebaseFirestoreException.Code.CANCELLED,
    FirebaseFirestoreException.Code.UNKNOWN,
    FirebaseFirestoreException.Code.UNIMPLEMENTED,
    FirebaseFirestoreException.Code.INTERNAL,
    FirebaseFirestoreException.Code.DATA_LOSS,
    FirebaseFirestoreException.Code.OK,
    -> DomainError.Unknown(name)
}

/**
 * Runs a suspend Firestore call, mapping any failure to a [DomainError] —
 * coroutine cancellation is always rethrown, never swallowed into a
 * [DomainResult.Failure].
 */
suspend fun <T> runCatchingFirestore(block: suspend () -> T): DomainResult<T> = try {
    DomainResult.Success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (error: Throwable) {
    DomainResult.Failure(error.toDomainError())
}

/** Same mapping as [runCatchingFirestore], named separately so Auth/Functions
 * call sites read naturally — the underlying exception-to-[DomainError]
 * logic is identical (single source of truth, see [toDomainError]). */
suspend fun <T> runCatchingAuth(block: suspend () -> T): DomainResult<T> = runCatchingFirestore(block)

/** Same mapping as [runCatchingFirestore]/[runCatchingAuth], named for
 * `FirebaseFunctions` callable call sites (`EngagementRepositoryImpl`). */
suspend fun <T> runCatchingFunctions(block: suspend () -> T): DomainResult<T> = runCatchingFirestore(block)
