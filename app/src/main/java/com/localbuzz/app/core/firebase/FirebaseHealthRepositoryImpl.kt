package com.localbuzz.app.core.firebase

import com.google.android.gms.tasks.Tasks
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.localbuzz.app.core.common.DispatcherProvider
import dagger.Lazy
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.inject.Inject

class FirebaseHealthRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val dispatcherProvider: DispatcherProvider,
) : FirebaseHealthRepository {

    override suspend fun checkHealth(): FirebaseHealthCheckResult {
        // Checked before ever touching Lazy<FirebaseFunctions> — when
        // Firebase isn't configured there is no FirebaseApp for
        // FirebaseFunctions.getInstance() to attach to.
        if (!firebaseAvailability.isConfigured) {
            return FirebaseHealthCheckResult.NotConfigured
        }

        return withContext(dispatcherProvider.io) {
            try {
                val callable = functionsLazy.get().getHttpsCallable(HEALTH_CHECK_FUNCTION_NAME)
                val result = Tasks.await(callable.call(), CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                parseHealthResponse(result.data)
                    ?.let { FirebaseHealthCheckResult.Healthy(it) }
                    ?: FirebaseHealthCheckResult.BackendError("The backend returned an unexpected response.")
            } catch (error: IllegalStateException) {
                // FirebaseApp/FirebaseFunctions failed to attach even though
                // isConfigured was true (see FirebaseInitializer).
                FirebaseHealthCheckResult.Unavailable
            } catch (error: TimeoutException) {
                FirebaseHealthCheckResult.NetworkError("The backend took too long to respond.")
            } catch (error: ExecutionException) {
                mapCallableFailure(error.cause)
            }
        }
    }

    private companion object {
        const val HEALTH_CHECK_FUNCTION_NAME = "healthCheck"
        const val CALL_TIMEOUT_SECONDS = 15L
    }
}

/**
 * Extracted as a top-level function (rather than a private method) so it's
 * directly unit-testable without a real Cloud Functions call — see
 * FirebaseHealthRepositoryImplTest.
 */
internal fun mapCallableFailure(cause: Throwable?): FirebaseHealthCheckResult {
    val functionsException = cause as? FirebaseFunctionsException
        ?: return FirebaseHealthCheckResult.NetworkError("Couldn't reach the backend. Check your connection.")

    return when (functionsException.code) {
        FirebaseFunctionsException.Code.UNAVAILABLE,
        FirebaseFunctionsException.Code.DEADLINE_EXCEEDED,
        -> FirebaseHealthCheckResult.NetworkError(
            "Couldn't reach the backend. Check your connection or that the emulator is running.",
        )
        else -> FirebaseHealthCheckResult.BackendError("The backend returned an error.")
    }
}
