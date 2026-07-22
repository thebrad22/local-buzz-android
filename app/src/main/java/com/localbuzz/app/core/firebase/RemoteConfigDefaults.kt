package com.localbuzz.app.core.firebase

import com.localbuzz.app.BuildConfig

/**
 * Local, safe defaults for every Remote Config key the app reads. These are
 * what the app uses before any fetch ever happens (or forever, if Firebase
 * isn't configured) — app startup must never depend on a network fetch
 * succeeding.
 *
 * Values here intentionally never enable an unfinished feature remotely —
 * `geminiEnabled`/`buzzEnabled` stay `false` until those chunks land, no
 * matter what a real Remote Config project might otherwise be tempted to
 * set, because the client code paths for them don't exist yet.
 */
object RemoteConfigDefaults {
    const val MAINTENANCE_MODE = false
    const val GEMINI_ENABLED = false
    const val BUZZ_ENABLED = false
    const val DEFAULT_SEARCH_RADIUS_MILES = 25L
    val MINIMUM_SUPPORTED_VERSION: String = BuildConfig.VERSION_NAME

    /** Suitable for `FirebaseRemoteConfig.setDefaultsAsync`. */
    fun asMap(): Map<String, Any> = mapOf(
        "maintenanceMode" to MAINTENANCE_MODE,
        "geminiEnabled" to GEMINI_ENABLED,
        "buzzEnabled" to BUZZ_ENABLED,
        "defaultSearchRadiusMiles" to DEFAULT_SEARCH_RADIUS_MILES,
        "minimumSupportedVersion" to MINIMUM_SUPPORTED_VERSION,
    )
}

/** Type-safe snapshot of the config values feature code actually reads. */
data class RemoteConfigValues(
    val maintenanceMode: Boolean,
    val geminiEnabled: Boolean,
    val buzzEnabled: Boolean,
    val defaultSearchRadiusMiles: Long,
    val minimumSupportedVersion: String,
)

interface RemoteConfigRepository {
    /**
     * Returns the current values synchronously from local defaults/cache —
     * never triggers or awaits a network fetch. Always returns
     * [RemoteConfigDefaults] when Firebase isn't configured.
     */
    fun currentValues(): RemoteConfigValues
}
