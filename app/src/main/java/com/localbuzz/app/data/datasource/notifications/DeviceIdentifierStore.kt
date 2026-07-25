package com.localbuzz.app.data.datasource.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.deviceIdentifierDataStore: DataStore<Preferences> by preferencesDataStore(name = "device_identifier")

/**
 * A random UUID generated once per install and persisted locally — the raw
 * material `RegisterFcmTokenUseCase` hashes into a deterministic per-device
 * `fcmTokens/{uid}/tokens/{tokenId}` document ID. An interface (matching
 * `HomeLocationStore`/`OnboardingDraftStore`'s established reason) so
 * use-case unit tests can fake it without Robolectric/a real DataStore.
 */
interface DeviceIdentifierStore {
    suspend fun getOrCreateDeviceId(): String
}

@Singleton
class AndroidDeviceIdentifierStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DeviceIdentifierStore {

    override suspend fun getOrCreateDeviceId(): String {
        val existing = context.deviceIdentifierDataStore.data.first()[DEVICE_ID_KEY]
        if (existing != null) return existing

        val generated = UUID.randomUUID().toString()
        context.deviceIdentifierDataStore.edit { prefs -> prefs[DEVICE_ID_KEY] = generated }
        return generated
    }

    private companion object {
        val DEVICE_ID_KEY = stringPreferencesKey("device_id")
    }
}
