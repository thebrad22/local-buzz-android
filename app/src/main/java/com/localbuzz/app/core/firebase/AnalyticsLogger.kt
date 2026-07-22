package com.localbuzz.app.core.firebase

import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Feature code logs through this interface, never `FirebaseAnalytics`
 * directly — so it behaves identically (a safe no-op) whether Firebase is
 * configured or not, and so no call site needs its own try/catch. The full
 * event taxonomy is defined later, alongside the features that emit it;
 * this chunk only proves the wiring is inert-by-default and never throws.
 *
 * Never pass sensitive data (precise location, private profile fields,
 * payment identifiers) as a parameter — APP_SPEC.md §8.
 */
interface AnalyticsLogger {
    fun logEvent(name: String, params: Map<String, String> = emptyMap())
}

@Singleton
class DefaultAnalyticsLogger @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val analyticsLazy: Lazy<FirebaseAnalytics>,
) : AnalyticsLogger {

    override fun logEvent(name: String, params: Map<String, String>) {
        if (!firebaseAvailability.isConfigured) return
        try {
            val bundle = Bundle().apply {
                params.forEach { (key, value) -> putString(key, value) }
            }
            analyticsLazy.get().logEvent(name, bundle)
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Analytics event dropped: Firebase not initialized", error)
        }
    }

    private companion object {
        const val TAG = "AnalyticsLogger"
    }
}
