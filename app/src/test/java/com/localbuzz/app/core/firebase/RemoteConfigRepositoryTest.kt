package com.localbuzz.app.core.firebase

import com.google.common.truth.Truth.assertThat
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import dagger.Lazy
import org.junit.Test

class RemoteConfigRepositoryTest {

    @Test
    fun `falls back to local defaults without touching Remote Config when not configured`() {
        val repository = DefaultRemoteConfigRepository(
            firebaseAvailability = FakeFirebaseAvailability(isConfigured = false),
            remoteConfigLazy = Lazy<FirebaseRemoteConfig> { error("must not be called when not configured") },
        )

        val values = repository.currentValues()

        assertThat(values.maintenanceMode).isEqualTo(RemoteConfigDefaults.MAINTENANCE_MODE)
        assertThat(values.geminiEnabled).isEqualTo(RemoteConfigDefaults.GEMINI_ENABLED)
        assertThat(values.buzzEnabled).isEqualTo(RemoteConfigDefaults.BUZZ_ENABLED)
        assertThat(values.defaultSearchRadiusMiles).isEqualTo(RemoteConfigDefaults.DEFAULT_SEARCH_RADIUS_MILES)
        assertThat(values.minimumSupportedVersion).isEqualTo(RemoteConfigDefaults.MINIMUM_SUPPORTED_VERSION)
    }

    @Test
    fun `unfinished features stay disabled by default`() {
        assertThat(RemoteConfigDefaults.GEMINI_ENABLED).isFalse()
        assertThat(RemoteConfigDefaults.BUZZ_ENABLED).isFalse()
        assertThat(RemoteConfigDefaults.MAINTENANCE_MODE).isFalse()
    }
}
