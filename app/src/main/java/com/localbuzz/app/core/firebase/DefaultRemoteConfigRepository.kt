package com.localbuzz.app.core.firebase

import android.util.Log
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads whatever Remote Config currently has cached/activated, seeded with
 * [RemoteConfigDefaults] via `setDefaultsAsync` so a value is always
 * available even before the first fetch ever completes (or if one never
 * does). Does not itself call `fetchAndActivate()` — triggering a remote
 * fetch is a deliberate future step, not something app startup should wait
 * on.
 */
@Singleton
class DefaultRemoteConfigRepository @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val remoteConfigLazy: Lazy<FirebaseRemoteConfig>,
) : RemoteConfigRepository {

    init {
        if (firebaseAvailability.isConfigured) {
            try {
                remoteConfigLazy.get().setDefaultsAsync(RemoteConfigDefaults.asMap())
            } catch (error: IllegalStateException) {
                Log.w(TAG, "Remote Config defaults not applied: Firebase not initialized", error)
            }
        }
    }

    override fun currentValues(): RemoteConfigValues {
        if (!firebaseAvailability.isConfigured) {
            return localDefaults()
        }
        return try {
            val remoteConfig = remoteConfigLazy.get()
            RemoteConfigValues(
                maintenanceMode = remoteConfig.getBoolean("maintenanceMode"),
                geminiEnabled = remoteConfig.getBoolean("geminiEnabled"),
                buzzEnabled = remoteConfig.getBoolean("buzzEnabled"),
                defaultSearchRadiusMiles = remoteConfig.getLong("defaultSearchRadiusMiles"),
                minimumSupportedVersion = remoteConfig.getString("minimumSupportedVersion"),
            )
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Remote Config read failed: Firebase not initialized", error)
            localDefaults()
        }
    }

    private fun localDefaults() = RemoteConfigValues(
        maintenanceMode = RemoteConfigDefaults.MAINTENANCE_MODE,
        geminiEnabled = RemoteConfigDefaults.GEMINI_ENABLED,
        buzzEnabled = RemoteConfigDefaults.BUZZ_ENABLED,
        defaultSearchRadiusMiles = RemoteConfigDefaults.DEFAULT_SEARCH_RADIUS_MILES,
        minimumSupportedVersion = RemoteConfigDefaults.MINIMUM_SUPPORTED_VERSION,
    )

    private companion object {
        const val TAG = "RemoteConfigRepository"
    }
}
