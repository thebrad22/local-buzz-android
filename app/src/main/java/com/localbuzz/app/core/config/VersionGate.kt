package com.localbuzz.app.core.config

/**
 * Semantic-version comparison for the minimum-supported-version /
 * recommended-version gate (`ANALYTICS_AND_CONFIG.md`'s "Minimum supported
 * version" section). Uses semantic-version string comparison, consistently
 * — matches the type `core.firebase.RemoteConfigRepository`'s existing
 * `minimumSupportedVersion` key already uses (a `String`, compared against
 * `BuildConfig.VERSION_NAME`, itself a semantic-version string per the
 * Gradle version catalog), rather than introducing a second,
 * integer-version-code scheme the brief also mentions as an option. Pure
 * — no Android/Play Store dependency, so it's directly unit testable.
 */
enum class VersionStatus { SUPPORTED, RECOMMENDED_UPDATE, REQUIRED_UPDATE }

data class SemanticVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    companion object {
        /** Returns `null` for a malformed string rather than throwing — a
         * malformed remote value must never crash version gating. */
        fun parse(value: String): SemanticVersion? {
            val parts = value.trim().substringBefore('-').substringBefore('+').split(".")
            if (parts.size < 1 || parts.size > 3) return null
            val numbers = parts.map { it.toIntOrNull() ?: return null }
            return SemanticVersion(
                major = numbers.getOrElse(0) { 0 },
                minor = numbers.getOrElse(1) { 0 },
                patch = numbers.getOrElse(2) { 0 },
            )
        }
    }
}

object VersionGate {
    /**
     * Compares [currentVersion] against [snapshot]'s minimum/recommended
     * versions. Falls back to [VersionStatus.SUPPORTED] whenever either
     * remote value fails to parse — an invalid remote value must never
     * force-block the app (ANALYTICS_AND_CONFIG.md: "Invalid remote
     * values rejected", "Last-known valid configuration retained").
     */
    fun evaluate(currentVersion: String, snapshot: AppConfigSnapshot): VersionStatus {
        val current = SemanticVersion.parse(currentVersion) ?: return VersionStatus.SUPPORTED
        val minimum = SemanticVersion.parse(snapshot.minimumSupportedVersion)
        val recommended = SemanticVersion.parse(snapshot.recommendedVersion)

        if (minimum != null && current < minimum) return VersionStatus.REQUIRED_UPDATE
        if (recommended != null && current < recommended) return VersionStatus.RECOMMENDED_UPDATE
        return VersionStatus.SUPPORTED
    }
}
