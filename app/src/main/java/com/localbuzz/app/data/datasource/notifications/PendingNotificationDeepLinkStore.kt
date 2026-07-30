package com.localbuzz.app.data.datasource.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.pendingNotificationDeepLinkDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "pending_notification_deep_link")

/**
 * Raw `type` + `data` for one notification tapped while signed out or
 * mid-onboarding — persisted so the app can route to it once authentication
 * and onboarding both complete ("If authentication or onboarding is
 * incomplete, preserve the pending deep link and route after completion").
 * Deliberately stores the *raw* type/data, not an already-resolved
 * [com.localbuzz.app.core.notifications.NotificationDestination] — a
 * consumer must still run it through
 * [com.localbuzz.app.core.notifications.resolveNotificationDestination]'s
 * allowlist at consume time, exactly like an immediate tap, so a stale or
 * tampered persisted value can never skip that validation.
 */
@Serializable
data class PendingNotificationDeepLink(val type: String, val data: Map<String, String>)

/**
 * Holds at most one pending deep link at a time — a second tap before the
 * first is consumed replaces it (last-tap-wins; this is "the one thing the
 * user most recently tried to open," not a missed-notification queue).
 * [consume] is read-and-clear so the same link is never replayed twice.
 *
 * An interface (matching [DeviceIdentifierStore]'s established reason) so
 * callers can be unit-tested without Robolectric/a real DataStore.
 *
 * **Not yet called from anywhere that saves into it.** The two real save
 * points — a cold-start `MainActivity.onNewIntent`/launch `Intent`, and
 * `core.firebase.NotificationRouter`'s foreground/background tap handling —
 * are both outside this chunk's file-ownership boundary, as is the app-start
 * routing that would call [consume] once auth/onboarding finish. This store
 * is the seam another session wires both ends to; see
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md`.
 */
interface PendingNotificationDeepLinkStore {
    suspend fun save(type: String, data: Map<String, String>)
    suspend fun consume(): PendingNotificationDeepLink?
}

@Singleton
class AndroidPendingNotificationDeepLinkStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PendingNotificationDeepLinkStore {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun save(type: String, data: Map<String, String>) {
        val serialized = json.encodeToString(
            PendingNotificationDeepLink.serializer(),
            PendingNotificationDeepLink(type, data),
        )
        context.pendingNotificationDeepLinkDataStore.edit { prefs -> prefs[PENDING_LINK_KEY] = serialized }
    }

    override suspend fun consume(): PendingNotificationDeepLink? {
        val serialized = context.pendingNotificationDeepLinkDataStore.data.first()[PENDING_LINK_KEY] ?: return null
        context.pendingNotificationDeepLinkDataStore.edit { prefs -> prefs.remove(PENDING_LINK_KEY) }
        return runCatching { json.decodeFromString(PendingNotificationDeepLink.serializer(), serialized) }.getOrNull()
    }

    private companion object {
        val PENDING_LINK_KEY = stringPreferencesKey("pending_notification_deep_link")
    }
}
