package com.localbuzz.app.core.firebase

import com.google.firebase.analytics.FirebaseAnalytics
import dagger.Lazy
import org.junit.Test

class AnalyticsLoggerTest {

    @Test
    fun `logEvent is a no-op and never touches FirebaseAnalytics when not configured`() {
        val logger = DefaultAnalyticsLogger(
            firebaseAvailability = FakeFirebaseAvailability(isConfigured = false),
            analyticsLazy = Lazy<FirebaseAnalytics> { error("must not be called when not configured") },
        )

        // Must not throw despite the Lazy erroring if it were ever invoked.
        logger.logEvent("test_event", mapOf("key" to "value"))
    }
}
