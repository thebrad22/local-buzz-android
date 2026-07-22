package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctionsException
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.concurrent.TimeoutException

class FirebaseErrorMapperTest {

    private fun firestoreException(code: FirebaseFirestoreException.Code) =
        FirebaseFirestoreException("test", code)

    /** [FirebaseFunctionsException]'s constructor is `internal` to the
     * Firebase SDK module — reflection (JVM-level, blind to Kotlin
     * `internal`) constructs a real instance, matching the pattern already
     * established in `FirebaseHealthRepositoryImplTest`. */
    private fun functionsException(code: FirebaseFunctionsException.Code): FirebaseFunctionsException {
        val constructor = FirebaseFunctionsException::class.java.getDeclaredConstructor(
            String::class.java,
            FirebaseFunctionsException.Code::class.java,
            Any::class.java,
        )
        constructor.isAccessible = true
        return constructor.newInstance("test", code, null)
    }

    @Test
    fun `maps UNAUTHENTICATED to NotAuthenticated`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.UNAUTHENTICATED).toDomainError())
            .isEqualTo(DomainError.NotAuthenticated)
    }

    @Test
    fun `maps PERMISSION_DENIED to PermissionDenied`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.PERMISSION_DENIED).toDomainError())
            .isEqualTo(DomainError.PermissionDenied)
    }

    @Test
    fun `maps NOT_FOUND to NotFound`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.NOT_FOUND).toDomainError())
            .isEqualTo(DomainError.NotFound)
    }

    @Test
    fun `maps ALREADY_EXISTS and ABORTED to Conflict`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.ALREADY_EXISTS).toDomainError())
            .isEqualTo(DomainError.Conflict)
        assertThat(firestoreException(FirebaseFirestoreException.Code.ABORTED).toDomainError())
            .isEqualTo(DomainError.Conflict)
    }

    @Test
    fun `maps INVALID_ARGUMENT FAILED_PRECONDITION and OUT_OF_RANGE to Validation`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.INVALID_ARGUMENT).toDomainError())
            .isInstanceOf(DomainError.Validation::class.java)
        assertThat(firestoreException(FirebaseFirestoreException.Code.FAILED_PRECONDITION).toDomainError())
            .isInstanceOf(DomainError.Validation::class.java)
        assertThat(firestoreException(FirebaseFirestoreException.Code.OUT_OF_RANGE).toDomainError())
            .isInstanceOf(DomainError.Validation::class.java)
    }

    @Test
    fun `maps RESOURCE_EXHAUSTED to QuotaExceeded`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED).toDomainError())
            .isEqualTo(DomainError.QuotaExceeded)
    }

    @Test
    fun `maps UNAVAILABLE to Offline`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.UNAVAILABLE).toDomainError())
            .isEqualTo(DomainError.Offline)
    }

    @Test
    fun `maps DEADLINE_EXCEEDED to Network`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.DEADLINE_EXCEEDED).toDomainError())
            .isEqualTo(DomainError.Network)
    }

    @Test
    fun `maps unrecognized codes to Unknown`() {
        assertThat(firestoreException(FirebaseFirestoreException.Code.INTERNAL).toDomainError())
            .isInstanceOf(DomainError.Unknown::class.java)
    }

    @Test
    fun `maps a plain IllegalArgumentException to Validation`() {
        assertThat(IllegalArgumentException("bad input").toDomainError())
            .isInstanceOf(DomainError.Validation::class.java)
    }

    @Test
    fun `maps an unrecognized throwable to Unknown`() {
        assertThat(RuntimeException("boom").toDomainError()).isInstanceOf(DomainError.Unknown::class.java)
    }

    @Test
    fun `runCatchingFirestore wraps a successful call as Success`() = runTest {
        val result = runCatchingFirestore { 42 }
        assertThat(result).isEqualTo(DomainResult.Success(42))
    }

    @Test
    fun `runCatchingFirestore wraps a thrown exception as Failure`() = runTest {
        val result = runCatchingFirestore<Int> {
            throw firestoreException(FirebaseFirestoreException.Code.NOT_FOUND)
        }
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotFound))
    }

    @Test(expected = CancellationException::class)
    fun `runCatchingFirestore rethrows coroutine cancellation instead of wrapping it`() = runTest {
        runCatchingFirestore<Int> { throw CancellationException("cancelled") }
    }

    // ---- FirebaseFunctionsException (provisionUserProfile callable) ----

    @Test
    fun `maps functions UNAUTHENTICATED to NotAuthenticated`() {
        assertThat(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED).toDomainError())
            .isEqualTo(DomainError.NotAuthenticated)
    }

    @Test
    fun `maps functions PERMISSION_DENIED to PermissionDenied`() {
        assertThat(functionsException(FirebaseFunctionsException.Code.PERMISSION_DENIED).toDomainError())
            .isEqualTo(DomainError.PermissionDenied)
    }

    @Test
    fun `maps functions INVALID_ARGUMENT to Validation`() {
        assertThat(functionsException(FirebaseFunctionsException.Code.INVALID_ARGUMENT).toDomainError())
            .isInstanceOf(DomainError.Validation::class.java)
    }

    @Test
    fun `maps functions RESOURCE_EXHAUSTED to QuotaExceeded`() {
        assertThat(functionsException(FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED).toDomainError())
            .isEqualTo(DomainError.QuotaExceeded)
    }

    @Test
    fun `maps functions UNAVAILABLE to Offline`() {
        assertThat(functionsException(FirebaseFunctionsException.Code.UNAVAILABLE).toDomainError())
            .isEqualTo(DomainError.Offline)
    }

    // ---- Firebase Auth exceptions ----

    @Test
    fun `maps FirebaseAuthWeakPasswordException to WeakPassword`() {
        assertThat(FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "test", "reason").toDomainError())
            .isEqualTo(DomainError.WeakPassword)
    }

    @Test
    fun `maps FirebaseAuthUserCollisionException to EmailAlreadyInUse`() {
        assertThat(FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "test").toDomainError())
            .isEqualTo(DomainError.EmailAlreadyInUse)
    }

    @Test
    fun `maps FirebaseAuthInvalidUserException ERROR_USER_DISABLED to UserDisabled`() {
        assertThat(FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "test").toDomainError())
            .isEqualTo(DomainError.UserDisabled)
    }

    @Test
    fun `maps FirebaseAuthInvalidUserException ERROR_USER_NOT_FOUND to InvalidCredentials`() {
        assertThat(FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "test").toDomainError())
            .isEqualTo(DomainError.InvalidCredentials)
    }

    @Test
    fun `maps FirebaseAuthInvalidUserException ERROR_REQUIRES_RECENT_LOGIN to RequiresRecentLogin`() {
        assertThat(FirebaseAuthInvalidUserException("ERROR_REQUIRES_RECENT_LOGIN", "test").toDomainError())
            .isEqualTo(DomainError.RequiresRecentLogin)
    }

    @Test
    fun `maps a plain FirebaseAuthInvalidCredentialsException to InvalidCredentials`() {
        assertThat(FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "test").toDomainError())
            .isEqualTo(DomainError.InvalidCredentials)
    }

    @Test
    fun `maps FirebaseTooManyRequestsException to TooManyRequests`() {
        assertThat(FirebaseTooManyRequestsException("test").toDomainError())
            .isEqualTo(DomainError.TooManyRequests)
    }

    @Test
    fun `maps a bare TimeoutException to Network`() {
        assertThat(TimeoutException("test").toDomainError()).isEqualTo(DomainError.Network)
    }

    @Test
    fun `runCatchingAuth wraps a successful call as Success`() = runTest {
        assertThat(runCatchingAuth { 7 }).isEqualTo(DomainResult.Success(7))
    }

    @Test
    fun `runCatchingAuth maps a thrown auth exception as Failure`() = runTest {
        val result = runCatchingAuth<Int> {
            throw FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "test")
        }
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.UserDisabled))
    }
}
