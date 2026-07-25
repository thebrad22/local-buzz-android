package com.localbuzz.app.core.analytics

import com.localbuzz.app.core.firebase.AnalyticsLogger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * The only analytics entry point feature code should call — wraps
 * `core.firebase.AnalyticsLogger` (the already-wired Firebase Analytics
 * abstraction from Chunk 2) rather than duplicating it, adding two things
 * that interface doesn't have on its own: (1) a closed [AnalyticsEvent]
 * allowlist so an arbitrary event name/param can never be logged, and (2)
 * consent gating via [ConsentStore]. Never blocks the caller on a
 * DataStore read failure — defaults to "enabled" (matching
 * [ConsentStore]'s own safe defaults) rather than silently dropping events
 * if consent state can't be read for some reason.
 */
interface PrivacyAnalyticsLogger {
    suspend fun logEvent(event: AnalyticsEvent)
}

@Singleton
class DefaultPrivacyAnalyticsLogger @Inject constructor(
    private val analyticsLogger: AnalyticsLogger,
    private val consentStore: ConsentStore,
) : PrivacyAnalyticsLogger {

    override suspend fun logEvent(event: AnalyticsEvent) {
        val consent = runCatching { consentStore.observe().first() }.getOrNull()
        if (consent?.analyticsEnabled == false) return

        val params = event.params().filterKeys { key -> !isSensitiveParamKey(key) }
        analyticsLogger.logEvent(event.name, params)
    }
}
