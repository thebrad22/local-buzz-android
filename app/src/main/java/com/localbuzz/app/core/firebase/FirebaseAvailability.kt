package com.localbuzz.app.core.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.localbuzz.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reports whether Firebase is actually configured/initialized, without ever
 * throwing if it isn't. Later chunks (Firebase setup, auth, Firestore, etc.)
 * should query this before touching any Firebase API, so a missing
 * `google-services.json` degrades to an honest "unavailable" state instead of
 * crashing the app (APP_SPEC.md §6, §9: never fabricate, never crash).
 */
interface FirebaseAvailability {
    /** True only when `google-services.json` was present at build time. */
    val isConfigured: Boolean

    /** True when a `FirebaseApp` instance was actually initialized at runtime. */
    fun isInitialized(): Boolean
}

@Singleton
class DefaultFirebaseAvailability @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : FirebaseAvailability {

    override val isConfigured: Boolean = BuildConfig.FIREBASE_CONFIGURED

    override fun isInitialized(): Boolean {
        if (!isConfigured) return false
        return try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Firebase not initialized", error)
            false
        }
    }

    private companion object {
        const val TAG = "FirebaseAvailability"
    }
}
