package com.localbuzz.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localbuzz.app.domain.model.OnboardingProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.onboardingDraftDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "onboarding_draft",
)

/**
 * Full-app-restart recovery for in-progress onboarding — coarser-grained
 * than `SavedStateHandle` (written once per step transition, not every
 * keystroke), keyed per-uid so a shared device never resumes one account's
 * draft into another's onboarding flow. Cleared on confirmed completion and
 * on sign-out (`SessionCoordinator`).
 *
 * An interface (not just a concrete class) purely so `OnboardingViewModel`
 * is unit-testable with a plain in-memory fake instead of needing
 * Robolectric just to exercise a real DataStore.
 */
interface OnboardingDraftStore {
    suspend fun save(uid: String, progress: OnboardingProgress)
    suspend fun load(uid: String): OnboardingProgress?
    suspend fun clear(uid: String)
}

@Singleton
class AndroidOnboardingDraftStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : OnboardingDraftStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun save(uid: String, progress: OnboardingProgress) {
        val serialized = json.encodeToString(OnboardingDraftDto.serializer(), progress.toDraftDto())
        context.onboardingDraftDataStore.edit { prefs -> prefs[keyFor(uid)] = serialized }
    }

    override suspend fun load(uid: String): OnboardingProgress? {
        val serialized = context.onboardingDraftDataStore.data.first()[keyFor(uid)] ?: return null
        return runCatching { json.decodeFromString(OnboardingDraftDto.serializer(), serialized) }
            .getOrNull()
            ?.toDomain()
    }

    override suspend fun clear(uid: String) {
        context.onboardingDraftDataStore.edit { prefs -> prefs.remove(keyFor(uid)) }
    }

    private fun keyFor(uid: String) = stringPreferencesKey("draft_$uid")
}
