package com.localbuzz.app.core.config

import com.localbuzz.app.BuildConfig

/**
 * Every admin-configurable Remote Config / `appConfig` key
 * (`ANALYTICS_AND_CONFIG.md`), its type, safe local default, and (for
 * numeric keys) clamp bounds — the Kotlin-side mirror of
 * `functions/src/services/config/remoteConfigValidation.ts`'s
 * `CONFIG_KEY_SPECS`. The two are kept in sync only by both quoting the
 * same key names/bounds (no shared code between a Cloud Function and an
 * Android app), same as that file's own doc comment says.
 *
 * `maintenanceMode`/`minimumSupportedVersion` intentionally reuse the
 * exact key names already read by `core.firebase.RemoteConfigRepository`
 * (Chunk 2) rather than introducing parallel `maintenanceEnabled`/
 * differently-named keys — one Remote Config key per real-world concept,
 * not two. See `AppConfigRepository`'s doc comment for how the two
 * repositories divide the work.
 */
enum class ConfigValueType { STRING, NUMBER, BOOLEAN }

data class ConfigKeySpec(
    val type: ConfigValueType,
    val min: Double? = null,
    val max: Double? = null,
    val default: Any,
)

object AppConfigContract {
    const val KEY_GEMINI_DISCOVERY_MODEL = "geminiDiscoveryModel"
    const val KEY_GEMINI_OPTIMIZATION_MODEL = "geminiOptimizationModel"
    const val KEY_GEMINI_MODERATION_MODEL = "geminiModerationModel"
    const val KEY_FREE_DISCOVERY_QUOTA = "freeDiscoveryQuota"
    const val KEY_PRO_DISCOVERY_QUOTA = "proDiscoveryQuota"
    const val KEY_FREE_OPTIMIZATION_QUOTA = "freeOptimizationQuota"
    const val KEY_PRO_OPTIMIZATION_QUOTA = "proOptimizationQuota"
    const val KEY_BUZZ_SLOW_MODE_SECONDS = "buzzSlowModeSeconds"
    const val KEY_BUZZ_MESSAGE_LENGTH = "buzzMessageLength"
    const val KEY_PROFILE_IMAGE_MAX_BYTES = "profileImageMaxBytes"
    const val KEY_BUSINESS_IMAGE_MAX_BYTES = "businessImageMaxBytes"
    const val KEY_BUZZ_IMAGE_MAX_BYTES = "buzzImageMaxBytes"
    const val KEY_VERIFICATION_FILE_MAX_BYTES = "verificationFileMaxBytes"
    const val KEY_MAXIMUM_SEARCH_RADIUS = "maximumSearchRadius"
    const val KEY_FEATURE_BUZZ_ENABLED = "featureBuzzEnabled"
    const val KEY_FEATURE_GEMINI_DISCOVERY_ENABLED = "featureGeminiDiscoveryEnabled"
    const val KEY_FEATURE_GEMINI_OPTIMIZATION_ENABLED = "featureGeminiOptimizationEnabled"
    const val KEY_FEATURE_BUSINESS_REGISTRATION_ENABLED = "featureBusinessRegistrationEnabled"
    /** Reuses `core.firebase.RemoteConfigRepository`'s existing `maintenanceMode` key — see file doc comment. */
    const val KEY_MAINTENANCE_ENABLED = "maintenanceMode"
    const val KEY_MAINTENANCE_MESSAGE = "maintenanceMessage"
    /** Reuses the existing `minimumSupportedVersion` key (semantic-version string, matching its current type). */
    const val KEY_MINIMUM_SUPPORTED_VERSION = "minimumSupportedVersion"
    const val KEY_RECOMMENDED_VERSION = "recommendedVersion"
    const val KEY_SPONSORED_FREQUENCY = "sponsoredFrequency"
    const val KEY_WEEKEND_RECOMMENDATION_FREQUENCY = "weekendRecommendationFrequency"

    /** Search-radius options are a small fixed list, not a single scalar — kept separate from [SPECS]. */
    const val KEY_SEARCH_RADIUS_OPTIONS = "searchRadiusOptions"
    val DEFAULT_SEARCH_RADIUS_OPTIONS = listOf(5, 10, 25, 50)

    val SPECS: Map<String, ConfigKeySpec> = mapOf(
        KEY_GEMINI_DISCOVERY_MODEL to ConfigKeySpec(ConfigValueType.STRING, default = "gemini-2.5-flash"),
        KEY_GEMINI_OPTIMIZATION_MODEL to ConfigKeySpec(ConfigValueType.STRING, default = "gemini-2.5-flash"),
        KEY_GEMINI_MODERATION_MODEL to ConfigKeySpec(ConfigValueType.STRING, default = "gemini-2.5-flash"),
        KEY_FREE_DISCOVERY_QUOTA to ConfigKeySpec(ConfigValueType.NUMBER, 0.0, 100.0, default = 5L),
        KEY_PRO_DISCOVERY_QUOTA to ConfigKeySpec(ConfigValueType.NUMBER, 0.0, 1000.0, default = 50L),
        KEY_FREE_OPTIMIZATION_QUOTA to ConfigKeySpec(ConfigValueType.NUMBER, 0.0, 100.0, default = 2L),
        KEY_PRO_OPTIMIZATION_QUOTA to ConfigKeySpec(ConfigValueType.NUMBER, 0.0, 1000.0, default = 20L),
        KEY_BUZZ_SLOW_MODE_SECONDS to ConfigKeySpec(ConfigValueType.NUMBER, 0.0, 300.0, default = 5L),
        KEY_BUZZ_MESSAGE_LENGTH to ConfigKeySpec(ConfigValueType.NUMBER, 1.0, 2000.0, default = 500L),
        KEY_PROFILE_IMAGE_MAX_BYTES to ConfigKeySpec(ConfigValueType.NUMBER, 1024.0, 20_000_000.0, default = 5_000_000L),
        KEY_BUSINESS_IMAGE_MAX_BYTES to ConfigKeySpec(ConfigValueType.NUMBER, 1024.0, 20_000_000.0, default = 5_000_000L),
        KEY_BUZZ_IMAGE_MAX_BYTES to ConfigKeySpec(ConfigValueType.NUMBER, 1024.0, 20_000_000.0, default = 5_000_000L),
        KEY_VERIFICATION_FILE_MAX_BYTES to ConfigKeySpec(ConfigValueType.NUMBER, 1024.0, 20_000_000.0, default = 10_000_000L),
        KEY_MAXIMUM_SEARCH_RADIUS to ConfigKeySpec(ConfigValueType.NUMBER, 1.0, 200.0, default = 50L),
        KEY_FEATURE_BUZZ_ENABLED to ConfigKeySpec(ConfigValueType.BOOLEAN, default = false),
        KEY_FEATURE_GEMINI_DISCOVERY_ENABLED to ConfigKeySpec(ConfigValueType.BOOLEAN, default = false),
        KEY_FEATURE_GEMINI_OPTIMIZATION_ENABLED to ConfigKeySpec(ConfigValueType.BOOLEAN, default = false),
        KEY_FEATURE_BUSINESS_REGISTRATION_ENABLED to ConfigKeySpec(ConfigValueType.BOOLEAN, default = false),
        KEY_MAINTENANCE_ENABLED to ConfigKeySpec(ConfigValueType.BOOLEAN, default = false),
        KEY_MAINTENANCE_MESSAGE to ConfigKeySpec(ConfigValueType.STRING, default = "LocalBuzz is temporarily down for maintenance. Please try again soon."),
        // Default to the current build's own version — until Remote Config
        // says otherwise, assume this build is itself both the minimum and
        // the recommended version (matches `RemoteConfigDefaults`'s existing
        // `minimumSupportedVersion` precedent from Chunk 2).
        KEY_MINIMUM_SUPPORTED_VERSION to ConfigKeySpec(ConfigValueType.STRING, default = BuildConfig.VERSION_NAME),
        KEY_RECOMMENDED_VERSION to ConfigKeySpec(ConfigValueType.STRING, default = BuildConfig.VERSION_NAME),
        KEY_SPONSORED_FREQUENCY to ConfigKeySpec(ConfigValueType.NUMBER, 1.0, 50.0, default = 6L),
        KEY_WEEKEND_RECOMMENDATION_FREQUENCY to ConfigKeySpec(ConfigValueType.NUMBER, 1.0, 50.0, default = 3L),
    )

    /** Clamps a numeric value into its key's `[min, max]` — mirrors
     * `clampAndValidateConfigValues` on the Functions side. Unknown keys or
     * non-numeric specs pass the value through unchanged. */
    fun clampNumeric(key: String, value: Long): Long {
        val spec = SPECS[key] ?: return value
        if (spec.type != ConfigValueType.NUMBER) return value
        val min = spec.min?.toLong() ?: Long.MIN_VALUE
        val max = spec.max?.toLong() ?: Long.MAX_VALUE
        return value.coerceIn(min, max)
    }
}
