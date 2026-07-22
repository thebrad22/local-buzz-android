package com.localbuzz.app.data.datasource.functions

import com.google.android.gms.tasks.Tasks
import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.mapper.runCatchingAuth
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import dagger.Lazy
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

/**
 * The callable-function counterpart to
 * [com.localbuzz.app.data.datasource.firestore.firestoreCall]: bails out to
 * [DomainError.BackendUnavailable] before touching `Lazy<FirebaseFunctions>`
 * if Firebase isn't configured, runs the call on [DispatcherProvider.io],
 * and maps failures through the same [com.localbuzz.app.data.mapper.toDomainError]
 * used everywhere else. `Tasks.await` wraps the real failure in an
 * [ExecutionException] — unwrapped here so `FirebaseFunctionsException`
 * mapping actually applies instead of falling through to
 * [DomainError.Unknown].
 */
suspend fun <T> callableCall(
    firebaseAvailability: FirebaseAvailability,
    functionsLazy: Lazy<FirebaseFunctions>,
    dispatcherProvider: DispatcherProvider,
    functionName: String,
    payload: Any?,
    timeoutSeconds: Long = 15L,
    parseResult: (Any?) -> T,
): DomainResult<T> {
    if (!firebaseAvailability.isConfigured) {
        return DomainResult.Failure(DomainError.BackendUnavailable)
    }
    return withContext(dispatcherProvider.io) {
        runCatchingAuth {
            try {
                val callable = functionsLazy.get().getHttpsCallable(functionName)
                val result = Tasks.await(callable.call(payload), timeoutSeconds, TimeUnit.SECONDS)
                parseResult(result.data)
            } catch (wrapped: ExecutionException) {
                throw wrapped.cause ?: wrapped
            }
        }
    }
}
