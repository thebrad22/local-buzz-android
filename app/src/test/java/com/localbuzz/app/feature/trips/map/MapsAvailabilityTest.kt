package com.localbuzz.app.feature.trips.map

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A clean test checkout's `AndroidManifest.xml` has no `com.google.android.geo.API_KEY` meta-data (see that file, and `feature/trips/INTEGRATION_REQUIREMENTS.md`) — [MapsAvailability.isConfigured] must reflect that honestly rather than assuming maps work. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapsAvailabilityTest {

    @Test
    fun `reports not configured when no API key meta-data is present`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertThat(MapsAvailability.isConfigured(context)).isFalse()
    }
}
