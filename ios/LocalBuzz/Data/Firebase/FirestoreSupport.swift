import FirebaseFirestore
import Foundation

/// The one-line guard every Firestore repository method starts with: bail
/// out to `DomainError.backendUnavailable` before ever touching
/// `Firestore.firestore()` if Firebase isn't configured, then run the actual
/// call with Firebase errors mapped to `DomainError` (see
/// `runCatchingFirestore`). Mirrors Android's `firestoreCall`.
///
/// No `DispatcherProvider`/`withContext(Dispatchers.IO)` equivalent is
/// threaded through here — Swift's structured concurrency already runs
/// `async` Firestore SDK calls off the calling actor without a manual
/// dispatcher hop, and there is no Android-style "swap the dispatcher under
/// test" need since XCTest can await these directly. A deliberate
/// simplification versus Android's explicit `DispatcherProvider`, not an
/// oversight — flagged here since it's a cross-cutting architectural choice
/// downstream chunks should follow, not re-litigate per repository.
func firestoreCall<T: Sendable>(
    _ firebaseAvailability: FirebaseAvailability,
    _ block: () async throws -> T
) async -> DomainResult<T> {
    guard firebaseAvailability.isConfigured else {
        return .failure(.backendUnavailable)
    }
    return await runCatchingFirestore(block)
}

/// Same guard as `firestoreCall`, for a real-time `observe*` method: yields
/// `DomainError.backendUnavailable` once and finishes if Firebase isn't
/// configured, otherwise forwards `block`'s stream with every value wrapped
/// in `DomainResult.success` and every failure mapped to a single
/// `DomainResult.failure` (the underlying Firestore listener stops after an
/// error — see `DocumentReference.snapshotStream()`/`Query.snapshotStream()`).
/// Mirrors Android's `firestoreObserve`.
func firestoreObserve<T: Sendable>(
    _ firebaseAvailability: FirebaseAvailability,
    _ block: @escaping () -> AsyncThrowingStream<T, Error>
) -> AsyncStream<DomainResult<T>> {
    AsyncStream { continuation in
        guard firebaseAvailability.isConfigured else {
            continuation.yield(.failure(.backendUnavailable))
            continuation.finish()
            return
        }
        let task = Task {
            do {
                for try await value in block() {
                    continuation.yield(.success(value))
                }
                continuation.finish()
            } catch {
                continuation.yield(.failure(FirebaseErrorMapper.toDomainError(error)))
                continuation.finish()
            }
        }
        continuation.onTermination = { _ in task.cancel() }
    }
}

/// Wraps `addSnapshotListener` as a cold `AsyncThrowingStream` for real-time
/// document observation — the only place a raw Firestore listener is
/// created. Callers map each `DocumentSnapshot` to a domain type
/// immediately; nothing outside `Data/` ever sees the snapshot itself.
/// Mirrors Android's `DocumentReference.snapshotFlow()`.
extension DocumentReference {
    func snapshotStream() -> AsyncThrowingStream<DocumentSnapshot, Error> {
        AsyncThrowingStream { continuation in
            let registration = addSnapshotListener { snapshot, error in
                if let error {
                    continuation.finish(throwing: error)
                    return
                }
                if let snapshot {
                    continuation.yield(snapshot)
                }
            }
            continuation.onTermination = { _ in registration.remove() }
        }
    }
}

/// Same as `DocumentReference.snapshotStream()` but for a `Query`'s results.
/// Mirrors Android's `Query.snapshotFlow()`.
extension Query {
    func snapshotStream() -> AsyncThrowingStream<QuerySnapshot, Error> {
        AsyncThrowingStream { continuation in
            let registration = addSnapshotListener { snapshot, error in
                if let error {
                    continuation.finish(throwing: error)
                    return
                }
                if let snapshot {
                    continuation.yield(snapshot)
                }
            }
            continuation.onTermination = { _ in registration.remove() }
        }
    }
}
