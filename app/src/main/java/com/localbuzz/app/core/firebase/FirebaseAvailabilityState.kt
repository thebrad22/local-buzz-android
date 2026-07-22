package com.localbuzz.app.core.firebase

/**
 * Richer lifecycle state than [FirebaseAvailability]'s two booleans —
 * [FirebaseInitializer] publishes this so UI (the debug screen today, real
 * error/offline banners in later chunks) can distinguish "never configured"
 * from "configured but failed to initialize" without inspecting exceptions
 * itself. [Unavailable.summary] is always a short, safe, user-facing string
 * — never a raw exception message, stack trace, or credential.
 */
sealed interface FirebaseAvailabilityState {
    /** No `google-services.json` was present at build time. */
    data object NotConfigured : FirebaseAvailabilityState

    /** Initialization is in progress (briefly, on app start). */
    data object Initializing : FirebaseAvailabilityState

    /** Firebase initialized successfully. */
    data class Available(val usingEmulators: Boolean) : FirebaseAvailabilityState

    /** Configured, but initialization itself failed (never thrown to the caller). */
    data class Unavailable(val summary: String) : FirebaseAvailabilityState
}
