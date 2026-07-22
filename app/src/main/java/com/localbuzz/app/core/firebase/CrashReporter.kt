package com.localbuzz.app.core.firebase

import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Feature code reports non-fatal errors through this interface, never
 * `FirebaseCrashlytics` directly, so reporting is a safe no-op whenever
 * Firebase isn't configured. Never log a caught exception's message
 * verbatim if it might contain user-identifying data — pass a static
 * description instead (APP_SPEC.md §8).
 */
interface CrashReporter {
    fun recordException(throwable: Throwable)
    fun log(message: String)
}

@Singleton
class DefaultCrashReporter @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val crashlyticsLazy: Lazy<FirebaseCrashlytics>,
) : CrashReporter {

    override fun recordException(throwable: Throwable) {
        if (!firebaseAvailability.isConfigured) return
        try {
            crashlyticsLazy.get().recordException(throwable)
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Crash report dropped: Firebase not initialized", error)
        }
    }

    override fun log(message: String) {
        if (!firebaseAvailability.isConfigured) return
        try {
            crashlyticsLazy.get().log(message)
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Crash log dropped: Firebase not initialized", error)
        }
    }

    private companion object {
        const val TAG = "CrashReporter"
    }
}
