package com.localbuzz.app.core.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VersionGateTest {

    private fun snapshot(minimum: String, recommended: String) = AppConfigSnapshot(
        geminiDiscoveryModel = "", geminiOptimizationModel = "", geminiModerationModel = "",
        freeDiscoveryQuota = 0, proDiscoveryQuota = 0, freeOptimizationQuota = 0, proOptimizationQuota = 0,
        buzzSlowModeSeconds = 0, buzzMessageLength = 0, profileImageMaxBytes = 0, businessImageMaxBytes = 0,
        buzzImageMaxBytes = 0, verificationFileMaxBytes = 0, maximumSearchRadius = 0,
        searchRadiusOptions = emptyList(), featureBuzzEnabled = false, featureGeminiDiscoveryEnabled = false,
        featureGeminiOptimizationEnabled = false, featureBusinessRegistrationEnabled = false,
        maintenanceEnabled = false, maintenanceMessage = "", minimumSupportedVersion = minimum,
        recommendedVersion = recommended, sponsoredFrequency = 0, weekendRecommendationFrequency = 0,
    )

    @Test
    fun `parses a plain semantic version`() {
        assertThat(SemanticVersion.parse("1.2.3")).isEqualTo(SemanticVersion(1, 2, 3))
    }

    @Test
    fun `parses a version missing minor and patch as zero`() {
        assertThat(SemanticVersion.parse("2")).isEqualTo(SemanticVersion(2, 0, 0))
    }

    @Test
    fun `strips pre-release and build metadata suffixes`() {
        assertThat(SemanticVersion.parse("1.2.3-beta")).isEqualTo(SemanticVersion(1, 2, 3))
        assertThat(SemanticVersion.parse("1.2.3+build5")).isEqualTo(SemanticVersion(1, 2, 3))
    }

    @Test
    fun `returns null for a malformed version rather than throwing`() {
        assertThat(SemanticVersion.parse("not-a-version")).isNull()
        assertThat(SemanticVersion.parse("1.2.3.4.5")).isNull()
    }

    @Test
    fun `orders versions correctly`() {
        assertThat(SemanticVersion(1, 0, 0) < SemanticVersion(1, 1, 0)).isTrue()
        assertThat(SemanticVersion(2, 0, 0) > SemanticVersion(1, 9, 9)).isTrue()
        assertThat(SemanticVersion(1, 2, 3) == SemanticVersion(1, 2, 3)).isTrue()
    }

    @Test
    fun `current version below minimum requires update`() {
        val status = VersionGate.evaluate("1.0.0", snapshot(minimum = "2.0.0", recommended = "2.0.0"))
        assertThat(status).isEqualTo(VersionStatus.REQUIRED_UPDATE)
    }

    @Test
    fun `current version at minimum but below recommended suggests an update`() {
        val status = VersionGate.evaluate("2.0.0", snapshot(minimum = "2.0.0", recommended = "3.0.0"))
        assertThat(status).isEqualTo(VersionStatus.RECOMMENDED_UPDATE)
    }

    @Test
    fun `current version at or above recommended is fully supported`() {
        val status = VersionGate.evaluate("3.0.0", snapshot(minimum = "2.0.0", recommended = "3.0.0"))
        assertThat(status).isEqualTo(VersionStatus.SUPPORTED)
    }

    @Test
    fun `malformed remote minimum version never blocks the app`() {
        val status = VersionGate.evaluate("1.0.0", snapshot(minimum = "not-a-version", recommended = "not-a-version"))
        assertThat(status).isEqualTo(VersionStatus.SUPPORTED)
    }

    @Test
    fun `malformed current version is treated as supported, never a crash`() {
        val status = VersionGate.evaluate("garbage", snapshot(minimum = "1.0.0", recommended = "1.0.0"))
        assertThat(status).isEqualTo(VersionStatus.SUPPORTED)
    }
}
