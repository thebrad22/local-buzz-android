package com.localbuzz.app.core.analytics

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.analyticsConsentDataStore: DataStore<Preferences> by preferencesDataStore(name = "analytics_consent")

/** The three independently-togglable collection states
 * `ANALYTICS_AND_CONFIG.md`'s "Consent and collection controls" section
 * calls for. [crashReportingEnabled] defaults to `true` and is
 * deliberately NOT gated the same way analytics/marketing are —
 * non-fatal crash diagnostics are operationally necessary to keep the app
 * stable, not a marketing signal (mirrors
 * `functions/src/contracts/analytics/schemas.ts`'s
 * `OPERATIONALLY_NECESSARY_DIAGNOSTICS`). */
data class ConsentState(
    val analyticsEnabled: Boolean,
    val crashReportingEnabled: Boolean,
    val marketingConsent: Boolean,
)

interface ConsentStore {
    fun observe(): Flow<ConsentState>
    suspend fun current(): ConsentState
    suspend fun setAnalyticsEnabled(enabled: Boolean)
    suspend fun setCrashReportingEnabled(enabled: Boolean)
    suspend fun setMarketingConsent(enabled: Boolean)
}

@Singleton
class AndroidConsentStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ConsentStore {

    override fun observe(): Flow<ConsentState> = context.analyticsConsentDataStore.data.map { prefs ->
        ConsentState(
            analyticsEnabled = prefs[ANALYTICS_ENABLED_KEY] ?: DEFAULT_ANALYTICS_ENABLED,
            crashReportingEnabled = prefs[CRASH_REPORTING_ENABLED_KEY] ?: DEFAULT_CRASH_REPORTING_ENABLED,
            marketingConsent = prefs[MARKETING_CONSENT_KEY] ?: DEFAULT_MARKETING_CONSENT,
        )
    }

    override suspend fun current(): ConsentState = observe().first()

    override suspend fun setAnalyticsEnabled(enabled: Boolean) {
        context.analyticsConsentDataStore.edit { it[ANALYTICS_ENABLED_KEY] = enabled }
    }

    override suspend fun setCrashReportingEnabled(enabled: Boolean) {
        context.analyticsConsentDataStore.edit { it[CRASH_REPORTING_ENABLED_KEY] = enabled }
    }

    override suspend fun setMarketingConsent(enabled: Boolean) {
        context.analyticsConsentDataStore.edit { it[MARKETING_CONSENT_KEY] = enabled }
    }

    private companion object {
        val ANALYTICS_ENABLED_KEY = booleanPreferencesKey("analytics_enabled")
        val CRASH_REPORTING_ENABLED_KEY = booleanPreferencesKey("crash_reporting_enabled")
        val MARKETING_CONSENT_KEY = booleanPreferencesKey("marketing_consent")
        const val DEFAULT_ANALYTICS_ENABLED = true
        const val DEFAULT_CRASH_REPORTING_ENABLED = true
        const val DEFAULT_MARKETING_CONSENT = false
    }
}
