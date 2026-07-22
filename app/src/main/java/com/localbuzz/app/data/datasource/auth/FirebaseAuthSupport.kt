package com.localbuzz.app.data.datasource.auth

import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.mapper.runCatchingAuth
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.withContext

/**
 * The Auth counterpart to
 * [com.localbuzz.app.data.datasource.firestore.firestoreCall]: bails out to
 * [DomainError.BackendUnavailable] before touching `Lazy<FirebaseAuth>` if
 * Firebase isn't configured, then runs the call on [DispatcherProvider.io]
 * with exceptions mapped via [com.localbuzz.app.data.mapper.toDomainError].
 */
suspend fun <T> authCall(
    firebaseAvailability: FirebaseAvailability,
    dispatcherProvider: DispatcherProvider,
    block: suspend () -> T,
): DomainResult<T> {
    if (!firebaseAvailability.isConfigured) {
        return DomainResult.Failure(DomainError.BackendUnavailable)
    }
    return withContext(dispatcherProvider.io) {
        runCatchingAuth { block() }
    }
}
