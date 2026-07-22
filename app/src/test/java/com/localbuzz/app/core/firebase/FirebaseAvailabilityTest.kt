package com.localbuzz.app.core.firebase

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.BuildConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * `google-services.json` is intentionally absent from this repository (see
 * SETUP.md), so [FirebaseAvailability.isConfigured] must always be false for
 * a build produced from a clean checkout, and initialization must never be
 * reported without configuration.
 *
 * Pinned to SDK 34: Robolectric's bundled `android-all` jars lag behind the
 * project's compileSdk/targetSdk 36 (Android 16) — this only controls which
 * simulated framework Robolectric runs the test against, not the app's real
 * target SDK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirebaseAvailabilityTest {

    @Test
    fun `isConfigured mirrors BuildConfig FIREBASE_CONFIGURED`() {
        val availability: FirebaseAvailability = DefaultFirebaseAvailability(ApplicationProvider.getApplicationContext())
        assertThat(availability.isConfigured).isEqualTo(BuildConfig.FIREBASE_CONFIGURED)
    }

    @Test
    fun `never reports initialized when not configured`() {
        val availability: FirebaseAvailability = DefaultFirebaseAvailability(ApplicationProvider.getApplicationContext())
        if (!availability.isConfigured) {
            assertThat(availability.isInitialized()).isFalse()
        }
    }
}
