package com.localbuzz.app.core.firebase

import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.Lazy
import org.junit.Test

class CrashReporterTest {

    @Test
    fun `recordException is a no-op and never touches Crashlytics when not configured`() {
        val reporter = DefaultCrashReporter(
            firebaseAvailability = FakeFirebaseAvailability(isConfigured = false),
            crashlyticsLazy = Lazy<FirebaseCrashlytics> { error("must not be called when not configured") },
        )

        // Must not throw despite the Lazy erroring if it were ever invoked.
        reporter.recordException(RuntimeException("boom"))
        reporter.log("some diagnostic message")
    }
}
