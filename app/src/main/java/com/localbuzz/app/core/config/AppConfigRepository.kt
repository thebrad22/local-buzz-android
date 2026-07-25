package com.localbuzz.app.core.config

import android.util.Log
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.firebase.FirebaseAvailability
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

/** Type-safe snapshot of every admin-configurable value — a superset of
 * `core.firebase.RemoteConfigRepository.RemoteConfigValues` (Chunk 2's
 * narrower 5-key snapshot, which stays as-is; this repository reads the
 * same underlying `FirebaseRemoteConfig` instance independently rather
 * than wrapping that class, since it needs many more keys). See
 * `AppConfigContract`'s doc comment for why the two don't conflict —
 * `maintenanceMode`/`minimumSupportedVersion` are the same Remote Config
 * keys read two different ways, never two different keys for one concept.
 */
data class AppConfigSnapshot(
    val geminiDiscoveryModel: String,
    val geminiOptimizationModel: String,
    val geminiModerationModel: String,
    val freeDiscoveryQuota: Long,
    val proDiscoveryQuota: Long,
    val freeOptimizationQuota: Long,
    val proOptimizationQuota: Long,
    val buzzSlowModeSeconds: Long,
    val buzzMessageLength: Long,
    val profileImageMaxBytes: Long,
    val businessImageMaxBytes: Long,
    val buzzImageMaxBytes: Long,
    val verificationFileMaxBytes: Long,
    val maximumSearchRadius: Long,
    val searchRadiusOptions: List<Int>,
    val featureBuzzEnabled: Boolean,
    val featureGeminiDiscoveryEnabled: Boolean,
    val featureGeminiOptimizationEnabled: Boolean,
    val featureBusinessRegistrationEnabled: Boolean,
    val maintenanceEnabled: Boolean,
    val maintenanceMessage: String,
    val minimumSupportedVersion: String,
    val recommendedVersion: String,
    val sponsoredFrequency: Long,
    val weekendRecommendationFrequency: Long,
)

interface AppConfigRepository {
    /** Synchronous, from local defaults/last-fetched cache — never triggers
     * or awaits a network fetch, and never throws when Firebase isn't
     * configured (returns [AppConfigContract]'s defaults instead). App
     * startup, and every quota/limit/maintenance check, must be able to
     * call this with zero risk of blocking. */
    fun currentValues(): AppConfigSnapshot

    /** Triggers a real fetch with the given minimum interval, then
     * activates it if successful. Failures are swallowed — the last-known
     * valid configuration (or the local default) is always what
     * [currentValues] keeps returning; this never surfaces an error to the
     * caller, matching "the app works when Remote Config is unavailable." */
    suspend fun refresh()
}

@Singleton
class DefaultAppConfigRepository @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val remoteConfigLazy: Lazy<FirebaseRemoteConfig>,
) : AppConfigRepository {

    init {
        if (firebaseAvailability.isConfigured) {
            try {
                val defaults = AppConfigContract.SPECS.mapValues { it.value.default } +
                    mapOf(AppConfigContract.KEY_SEARCH_RADIUS_OPTIONS to AppConfigContract.DEFAULT_SEARCH_RADIUS_OPTIONS.joinToString(","))
                remoteConfigLazy.get().setDefaultsAsync(defaults)
            } catch (error: IllegalStateException) {
                Log.w(TAG, "AppConfig defaults not applied: Firebase not initialized", error)
            }
        }
    }

    override fun currentValues(): AppConfigSnapshot {
        if (!firebaseAvailability.isConfigured) return localDefaults()
        return try {
            val remoteConfig = remoteConfigLazy.get()
            fun long(key: String) = AppConfigContract.clampNumeric(key, remoteConfig.getLong(key))
            fun string(key: String) = remoteConfig.getString(key).ifBlank { AppConfigContract.SPECS[key]?.default as? String ?: "" }
            fun bool(key: String) = remoteConfig.getBoolean(key)

            AppConfigSnapshot(
                geminiDiscoveryModel = string(AppConfigContract.KEY_GEMINI_DISCOVERY_MODEL),
                geminiOptimizationModel = string(AppConfigContract.KEY_GEMINI_OPTIMIZATION_MODEL),
                geminiModerationModel = string(AppConfigContract.KEY_GEMINI_MODERATION_MODEL),
                freeDiscoveryQuota = long(AppConfigContract.KEY_FREE_DISCOVERY_QUOTA),
                proDiscoveryQuota = long(AppConfigContract.KEY_PRO_DISCOVERY_QUOTA),
                freeOptimizationQuota = long(AppConfigContract.KEY_FREE_OPTIMIZATION_QUOTA),
                proOptimizationQuota = long(AppConfigContract.KEY_PRO_OPTIMIZATION_QUOTA),
                buzzSlowModeSeconds = long(AppConfigContract.KEY_BUZZ_SLOW_MODE_SECONDS),
                buzzMessageLength = long(AppConfigContract.KEY_BUZZ_MESSAGE_LENGTH),
                profileImageMaxBytes = long(AppConfigContract.KEY_PROFILE_IMAGE_MAX_BYTES),
                businessImageMaxBytes = long(AppConfigContract.KEY_BUSINESS_IMAGE_MAX_BYTES),
                buzzImageMaxBytes = long(AppConfigContract.KEY_BUZZ_IMAGE_MAX_BYTES),
                verificationFileMaxBytes = long(AppConfigContract.KEY_VERIFICATION_FILE_MAX_BYTES),
                maximumSearchRadius = long(AppConfigContract.KEY_MAXIMUM_SEARCH_RADIUS),
                searchRadiusOptions = string(AppConfigContract.KEY_SEARCH_RADIUS_OPTIONS)
                    .split(",").mapNotNull { it.trim().toIntOrNull() }
                    .ifEmpty { AppConfigContract.DEFAULT_SEARCH_RADIUS_OPTIONS },
                featureBuzzEnabled = bool(AppConfigContract.KEY_FEATURE_BUZZ_ENABLED),
                featureGeminiDiscoveryEnabled = bool(AppConfigContract.KEY_FEATURE_GEMINI_DISCOVERY_ENABLED),
                featureGeminiOptimizationEnabled = bool(AppConfigContract.KEY_FEATURE_GEMINI_OPTIMIZATION_ENABLED),
                featureBusinessRegistrationEnabled = bool(AppConfigContract.KEY_FEATURE_BUSINESS_REGISTRATION_ENABLED),
                maintenanceEnabled = bool(AppConfigContract.KEY_MAINTENANCE_ENABLED),
                maintenanceMessage = string(AppConfigContract.KEY_MAINTENANCE_MESSAGE),
                minimumSupportedVersion = string(AppConfigContract.KEY_MINIMUM_SUPPORTED_VERSION),
                recommendedVersion = string(AppConfigContract.KEY_RECOMMENDED_VERSION),
                sponsoredFrequency = long(AppConfigContract.KEY_SPONSORED_FREQUENCY),
                weekendRecommendationFrequency = long(AppConfigContract.KEY_WEEKEND_RECOMMENDATION_FREQUENCY),
            )
        } catch (error: IllegalStateException) {
            Log.w(TAG, "AppConfig read failed: Firebase not initialized", error)
            localDefaults()
        }
    }

    override suspend fun refresh() {
        if (!firebaseAvailability.isConfigured) return
        runCatching {
            val remoteConfig = remoteConfigLazy.get()
            val minimumFetchIntervalSeconds = if (BuildConfig.DEBUG) 0L else 3600L
            remoteConfig.fetch(minimumFetchIntervalSeconds).await()
            remoteConfig.activate().await()
        }.onFailure { error ->
            // Never surfaced — last-known-valid config (or local defaults) remains active.
            Log.w(TAG, "AppConfig refresh failed, keeping last-known values", error)
        }
    }

    private fun localDefaults(): AppConfigSnapshot {
        fun spec(key: String) = AppConfigContract.SPECS.getValue(key)
        return AppConfigSnapshot(
            geminiDiscoveryModel = spec(AppConfigContract.KEY_GEMINI_DISCOVERY_MODEL).default as String,
            geminiOptimizationModel = spec(AppConfigContract.KEY_GEMINI_OPTIMIZATION_MODEL).default as String,
            geminiModerationModel = spec(AppConfigContract.KEY_GEMINI_MODERATION_MODEL).default as String,
            freeDiscoveryQuota = spec(AppConfigContract.KEY_FREE_DISCOVERY_QUOTA).default as Long,
            proDiscoveryQuota = spec(AppConfigContract.KEY_PRO_DISCOVERY_QUOTA).default as Long,
            freeOptimizationQuota = spec(AppConfigContract.KEY_FREE_OPTIMIZATION_QUOTA).default as Long,
            proOptimizationQuota = spec(AppConfigContract.KEY_PRO_OPTIMIZATION_QUOTA).default as Long,
            buzzSlowModeSeconds = spec(AppConfigContract.KEY_BUZZ_SLOW_MODE_SECONDS).default as Long,
            buzzMessageLength = spec(AppConfigContract.KEY_BUZZ_MESSAGE_LENGTH).default as Long,
            profileImageMaxBytes = spec(AppConfigContract.KEY_PROFILE_IMAGE_MAX_BYTES).default as Long,
            businessImageMaxBytes = spec(AppConfigContract.KEY_BUSINESS_IMAGE_MAX_BYTES).default as Long,
            buzzImageMaxBytes = spec(AppConfigContract.KEY_BUZZ_IMAGE_MAX_BYTES).default as Long,
            verificationFileMaxBytes = spec(AppConfigContract.KEY_VERIFICATION_FILE_MAX_BYTES).default as Long,
            maximumSearchRadius = spec(AppConfigContract.KEY_MAXIMUM_SEARCH_RADIUS).default as Long,
            searchRadiusOptions = AppConfigContract.DEFAULT_SEARCH_RADIUS_OPTIONS,
            featureBuzzEnabled = spec(AppConfigContract.KEY_FEATURE_BUZZ_ENABLED).default as Boolean,
            featureGeminiDiscoveryEnabled = spec(AppConfigContract.KEY_FEATURE_GEMINI_DISCOVERY_ENABLED).default as Boolean,
            featureGeminiOptimizationEnabled = spec(AppConfigContract.KEY_FEATURE_GEMINI_OPTIMIZATION_ENABLED).default as Boolean,
            featureBusinessRegistrationEnabled = spec(AppConfigContract.KEY_FEATURE_BUSINESS_REGISTRATION_ENABLED).default as Boolean,
            maintenanceEnabled = spec(AppConfigContract.KEY_MAINTENANCE_ENABLED).default as Boolean,
            maintenanceMessage = spec(AppConfigContract.KEY_MAINTENANCE_MESSAGE).default as String,
            minimumSupportedVersion = spec(AppConfigContract.KEY_MINIMUM_SUPPORTED_VERSION).default as String,
            recommendedVersion = spec(AppConfigContract.KEY_RECOMMENDED_VERSION).default as String,
            sponsoredFrequency = spec(AppConfigContract.KEY_SPONSORED_FREQUENCY).default as Long,
            weekendRecommendationFrequency = spec(AppConfigContract.KEY_WEEKEND_RECOMMENDATION_FREQUENCY).default as Long,
        )
    }

    private companion object {
        const val TAG = "AppConfigRepository"
    }
}
