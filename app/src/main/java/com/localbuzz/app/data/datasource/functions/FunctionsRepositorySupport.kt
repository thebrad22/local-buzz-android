package com.localbuzz.app.data.datasource.functions

import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.mapper.runCatchingFunctions
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.withContext

/**
 * Same guard/dispatch shape as `firestoreCall` (`FirestoreRepositorySupport.kt`)
 * for a `FirebaseFunctions` callable invocation — bails out to
 * [DomainError.BackendUnavailable] before ever touching a
 * `Lazy<FirebaseFunctions>` if Firebase isn't configured, then runs [block]
 * on [DispatcherProvider.io] with exceptions mapped via [runCatchingFunctions].
 */
suspend fun <T> functionsCall(
    firebaseAvailability: FirebaseAvailability,
    dispatcherProvider: DispatcherProvider,
    block: suspend () -> T,
): DomainResult<T> {
    if (!firebaseAvailability.isConfigured) {
        return DomainResult.Failure(DomainError.BackendUnavailable)
    }
    return withContext(dispatcherProvider.io) {
        runCatchingFunctions { block() }
    }
}
