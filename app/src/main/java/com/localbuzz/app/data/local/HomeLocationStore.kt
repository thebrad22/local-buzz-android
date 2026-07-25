package com.localbuzz.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localbuzz.app.domain.model.LocationSelection
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.homeLocationDataStore: DataStore<Preferences> by preferencesDataStore(name = "home_location")

/**
 * Local-only Home preferences Firestore doesn't appropriately cache: the
 * active *discovery* location (distinct from the onboarding-set default
 * home location in `PrivateProfile` — see `HOME_FEED.md`'s
 * default-vs-active-location section), recent location picks (capped at 5,
 * `APP_SPEC.md`), the selected category chip, and the last successful
 * refresh timestamp. An interface for the same reason `OnboardingDraftStore`
 * is one — a plain in-memory fake in ViewModel tests, no Robolectric needed.
 */
interface HomeLocationStore {
    suspend fun loadActiveLocation(): LocationSelection?
    suspend fun saveActiveLocation(selection: LocationSelection)
    suspend fun clearActiveLocation()

    suspend fun loadActiveRadiusMiles(): Int?
    suspend fun saveActiveRadiusMiles(radiusMiles: Int)

    suspend fun loadRecentLocations(): List<LocationSelection>
    suspend fun addRecentLocation(selection: LocationSelection)

    suspend fun loadSelectedCategoryChipId(): String
    suspend fun saveSelectedCategoryChipId(chipId: String)

    suspend fun loadLastSuccessfulRefreshEpochMillis(): Long?
    suspend fun saveLastSuccessfulRefreshEpochMillis(epochMillis: Long)
}

@Singleton
class AndroidHomeLocationStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : HomeLocationStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun loadActiveLocation(): LocationSelection? = readDraft().activeLocation?.toDomain()

    override suspend fun saveActiveLocation(selection: LocationSelection) {
        writeDraft { it.copy(activeLocation = selection.toDto()) }
    }

    override suspend fun clearActiveLocation() {
        writeDraft { it.copy(activeLocation = null) }
    }

    override suspend fun loadActiveRadiusMiles(): Int? = readDraft().activeRadiusMiles

    override suspend fun saveActiveRadiusMiles(radiusMiles: Int) {
        writeDraft { it.copy(activeRadiusMiles = radiusMiles) }
    }

    override suspend fun loadRecentLocations(): List<LocationSelection> =
        readDraft().recentLocations.map { it.toDomain() }

    override suspend fun addRecentLocation(selection: LocationSelection) {
        writeDraft { draft ->
            val deduped = draft.recentLocations.filterNot { it.label == selection.label }
            val updated = (listOf(selection.toDto()) + deduped).take(MAX_RECENT_LOCATIONS)
            draft.copy(recentLocations = updated)
        }
    }

    override suspend fun loadSelectedCategoryChipId(): String = readDraft().selectedCategoryChipId

    override suspend fun saveSelectedCategoryChipId(chipId: String) {
        writeDraft { it.copy(selectedCategoryChipId = chipId) }
    }

    override suspend fun loadLastSuccessfulRefreshEpochMillis(): Long? =
        readDraft().lastSuccessfulRefreshEpochMillis

    override suspend fun saveLastSuccessfulRefreshEpochMillis(epochMillis: Long) {
        writeDraft { it.copy(lastSuccessfulRefreshEpochMillis = epochMillis) }
    }

    private suspend fun readDraft(): HomeLocationDraftDto {
        val serialized = context.homeLocationDataStore.data.first()[DRAFT_KEY] ?: return HomeLocationDraftDto()
        return runCatching { json.decodeFromString(HomeLocationDraftDto.serializer(), serialized) }
            .getOrDefault(HomeLocationDraftDto())
    }

    private suspend fun writeDraft(transform: (HomeLocationDraftDto) -> HomeLocationDraftDto) {
        val updated = transform(readDraft())
        val serialized = json.encodeToString(HomeLocationDraftDto.serializer(), updated)
        context.homeLocationDataStore.edit { prefs -> prefs[DRAFT_KEY] = serialized }
    }

    private companion object {
        val DRAFT_KEY = stringPreferencesKey("home_location_draft")
        const val MAX_RECENT_LOCATIONS = 5
    }
}
