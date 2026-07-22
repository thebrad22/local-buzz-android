package com.localbuzz.app.core.firebase

import com.google.common.truth.Truth.assertThat
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.localbuzz.app.core.common.DispatcherProvider
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test

private class FakeDispatcherProvider(dispatcher: CoroutineDispatcher) : DispatcherProvider {
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val main: CoroutineDispatcher = dispatcher
}

/**
 * [FirebaseFunctionsException]'s constructor is `internal` to the Firebase
 * SDK module — the Kotlin compiler enforces that boundary at the source
 * level only, so reflection (a JVM-level operation, blind to Kotlin
 * `internal`) can still construct a real instance for testing
 * [mapCallableFailure] against every [FirebaseFunctionsException.Code].
 */
private fun newFunctionsException(
    code: FirebaseFunctionsException.Code,
    message: String = "test",
): FirebaseFunctionsException {
    val constructor = FirebaseFunctionsException::class.java.getDeclaredConstructor(
        String::class.java,
        FirebaseFunctionsException.Code::class.java,
        Any::class.java,
    )
    constructor.isAccessible = true
    return constructor.newInstance(message, code, null)
}

class FirebaseHealthRepositoryImplTest {

    @Test
    fun `checkHealth returns NotConfigured without ever touching FirebaseFunctions`() = runTest {
        val repository = FirebaseHealthRepositoryImpl(
            firebaseAvailability = FakeFirebaseAvailability(isConfigured = false),
            functionsLazy = Lazy<FirebaseFunctions> { error("must not be called when not configured") },
            dispatcherProvider = FakeDispatcherProvider(Dispatchers.Unconfined),
        )

        val result = repository.checkHealth()
        assertThat(result).isEqualTo(FirebaseHealthCheckResult.NotConfigured)
    }

    @Test
    fun `maps UNAVAILABLE to NetworkError`() {
        val exception = newFunctionsException(FirebaseFunctionsException.Code.UNAVAILABLE)
        val result = mapCallableFailure(exception)
        assertThat(result).isInstanceOf(FirebaseHealthCheckResult.NetworkError::class.java)
    }

    @Test
    fun `maps DEADLINE_EXCEEDED to NetworkError`() {
        val exception = newFunctionsException(FirebaseFunctionsException.Code.DEADLINE_EXCEEDED)
        val result = mapCallableFailure(exception)
        assertThat(result).isInstanceOf(FirebaseHealthCheckResult.NetworkError::class.java)
    }

    @Test
    fun `maps other function error codes to BackendError`() {
        val exception = newFunctionsException(FirebaseFunctionsException.Code.INTERNAL)
        val result = mapCallableFailure(exception)
        assertThat(result).isInstanceOf(FirebaseHealthCheckResult.BackendError::class.java)
    }

    @Test
    fun `maps a non-functions cause to NetworkError`() {
        val result = mapCallableFailure(RuntimeException("some other failure"))
        assertThat(result).isInstanceOf(FirebaseHealthCheckResult.NetworkError::class.java)
    }

    @Test
    fun `never surfaces the raw exception message`() {
        val secretLookingMessage = "token=abc123 stack at com.localbuzz.app.Foo"
        val exception = newFunctionsException(FirebaseFunctionsException.Code.INTERNAL, secretLookingMessage)
        val result = mapCallableFailure(exception) as FirebaseHealthCheckResult.BackendError
        assertThat(result.message).doesNotContain(secretLookingMessage)
    }
}
