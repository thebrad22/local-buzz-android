package com.localbuzz.app.data.datasource.firestore

import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.mapper.runCatchingFirestore
import com.localbuzz.app.data.mapper.toDomainError
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The one-line guard every Firestore repository method starts with: bail
 * out to [DomainError.BackendUnavailable] before ever touching a
 * `Lazy<FirebaseFirestore>` if Firebase isn't configured, then run the
 * actual call on [DispatcherProvider.io] with Firebase exceptions mapped to
 * [DomainError] (see [runCatchingFirestore]).
 */
suspend fun <T> firestoreCall(
    firebaseAvailability: FirebaseAvailability,
    dispatcherProvider: DispatcherProvider,
    block: suspend () -> T,
): DomainResult<T> {
    if (!firebaseAvailability.isConfigured) {
        return DomainResult.Failure(DomainError.BackendUnavailable)
    }
    return withContext(dispatcherProvider.io) {
        runCatchingFirestore { block() }
    }
}

/**
 * Same guard as [firestoreCall], for a real-time `observe*` method: emits
 * [DomainError.BackendUnavailable] once and completes if Firebase isn't
 * configured, otherwise forwards [block]'s Flow with every value wrapped in
 * [DomainResult.Success] and every failure mapped to a single
 * [DomainResult.Failure] (the underlying Firestore listener stops after an
 * error — see [com.localbuzz.app.data.datasource.firestore.snapshotFlow]).
 */
fun <T> firestoreObserve(
    firebaseAvailability: FirebaseAvailability,
    block: () -> Flow<T>,
): Flow<DomainResult<T>> = flow {
    if (!firebaseAvailability.isConfigured) {
        emit(DomainResult.Failure(DomainError.BackendUnavailable))
        return@flow
    }
    emitAll(
        block()
            .map<T, DomainResult<T>> { DomainResult.Success(it) }
            .catch { error -> emit(DomainResult.Failure(error.toDomainError())) },
    )
}
