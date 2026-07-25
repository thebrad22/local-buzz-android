package com.localbuzz.app.core.crashreporting

import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.firebase.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A thin, structured wrapper over `core.firebase.CrashReporter` (Chunk 2's
 * already-wired Crashlytics abstraction) rather than a duplicate
 * Crashlytics integration — adds build/version metadata, a feature-area
 * tag, and coarse app-state breadcrumbs to every report, per
 * `ADMIN_OPERATIONS.md`'s Crashlytics requirements. Never attaches email,
 * exact location, DOB, gender, auth/FCM tokens, RevenueCat `CustomerInfo`,
 * Stripe identifiers, full user-generated text, or verification documents
 * — callers pass a [featureArea] tag and a short, static [breadcrumb]
 * message, never a raw user-content string.
 */
interface AdminCrashReporter {
    fun recordNonFatal(throwable: Throwable, featureArea: String)
    fun breadcrumb(message: String, featureArea: String, appState: String? = null)
}

@Singleton
class DefaultAdminCrashReporter @Inject constructor(
    private val crashReporter: CrashReporter,
) : AdminCrashReporter {

    override fun recordNonFatal(throwable: Throwable, featureArea: String) {
        crashReporter.log(metadataLine(featureArea))
        crashReporter.recordException(throwable)
    }

    override fun breadcrumb(message: String, featureArea: String, appState: String?) {
        val suffix = appState?.let { " state=$it" }.orEmpty()
        crashReporter.log("${metadataLine(featureArea)} $message$suffix")
    }

    private fun metadataLine(featureArea: String): String =
        "[$featureArea] version=${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE}) build=${BuildConfig.BUILD_TYPE}"
}
