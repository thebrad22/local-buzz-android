package com.localbuzz.app.core.firebase

/** Result of a manual "Test Firebase Connection" check (debug info screen).
 * Deliberately not polled continuously — callers trigger [FirebaseHealthRepository.checkHealth]
 * on demand only. */
sealed interface FirebaseHealthCheckResult {
    /** No `google-services.json` — there is no backend to call. */
    data object NotConfigured : FirebaseHealthCheckResult
    data object Loading : FirebaseHealthCheckResult
    data class Healthy(val response: FirebaseHealthResponse) : FirebaseHealthCheckResult

    /** Couldn't reach the backend at all (no connection, emulator offline, etc.). */
    data class NetworkError(val message: String) : FirebaseHealthCheckResult

    /** Backend was reached but returned an error or an unexpected response shape. */
    data class BackendError(val message: String) : FirebaseHealthCheckResult

    /** Configured, but Firebase itself failed to initialize (see [FirebaseAvailabilityState.Unavailable]). */
    data object Unavailable : FirebaseHealthCheckResult
}

interface FirebaseHealthRepository {
    suspend fun checkHealth(): FirebaseHealthCheckResult
}
