package com.localbuzz.app.core.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MaintenanceGateTest {

    private fun snapshot(maintenanceEnabled: Boolean, message: String = "Down for maintenance") = AppConfigSnapshot(
        geminiDiscoveryModel = "", geminiOptimizationModel = "", geminiModerationModel = "",
        freeDiscoveryQuota = 0, proDiscoveryQuota = 0, freeOptimizationQuota = 0, proOptimizationQuota = 0,
        buzzSlowModeSeconds = 0, buzzMessageLength = 0, profileImageMaxBytes = 0, businessImageMaxBytes = 0,
        buzzImageMaxBytes = 0, verificationFileMaxBytes = 0, maximumSearchRadius = 0,
        searchRadiusOptions = emptyList(), featureBuzzEnabled = false, featureGeminiDiscoveryEnabled = false,
        featureGeminiOptimizationEnabled = false, featureBusinessRegistrationEnabled = false,
        maintenanceEnabled = maintenanceEnabled, maintenanceMessage = message, minimumSupportedVersion = "1.0.0",
        recommendedVersion = "1.0.0", sponsoredFrequency = 0, weekendRecommendationFrequency = 0,
    )

    @Test
    fun `blocks an ordinary user when maintenance is enabled`() {
        assertThat(MaintenanceGate.shouldBlock(snapshot(maintenanceEnabled = true), isAdmin = false)).isTrue()
    }

    @Test
    fun `never blocks when maintenance is disabled`() {
        assertThat(MaintenanceGate.shouldBlock(snapshot(maintenanceEnabled = false), isAdmin = false)).isFalse()
    }

    @Test
    fun `admin bypasses maintenance mode`() {
        assertThat(MaintenanceGate.shouldBlock(snapshot(maintenanceEnabled = true), isAdmin = true)).isFalse()
    }

    @Test
    fun `message reads through from the snapshot`() {
        assertThat(MaintenanceGate.message(snapshot(maintenanceEnabled = true, message = "Back soon!"))).isEqualTo("Back soon!")
    }
}
