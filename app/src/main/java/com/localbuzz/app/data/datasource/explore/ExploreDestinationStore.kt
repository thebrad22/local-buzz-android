package com.localbuzz.app.data.datasource.explore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.exploreDestinationDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "explore_destination")

/**
 * Explore's own "which city am I browsing" state -- deliberately a
 * **separate** DataStore from `data.local.HomeLocationStore`'s active
 * location and from the user's onboarding-set default
 * (`PrivateProfile.homeGeo` etc). Browsing another city in Explore never
 * overwrites either of those unless the user explicitly confirms "Set as
 * Default" (`ExploreDestinationController.setAsDefault`).
 */
interface ExploreDestinationStore {
    suspend fun loadActiveDestination(): LocationSelection?
    suspend fun saveActiveDestination(selection: LocationSelection)
    suspend fun clearActiveDestination()
    suspend fun loadRecentDestinations(): List<LocationSelection>
    suspend fun addRecentDestination(selection: LocationSelection)
}

@Serializable
private data class ExploreLocationSelectionDto(
    val label: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val geohash: String? = null,
    val city: String? = null,
    val state: String? = null,
    val country: String? = null,
    val postalCode: String? = null,
    val timezone: String? = null,
    val source: String = LocationSource.MANUAL.name,
    val accuracyCategory: String = LocationAccuracyCategory.UNKNOWN.name,
)

@Serializable
private data class ExploreDestinationDraftDto(
    val activeDestination: ExploreLocationSelectionDto? = null,
    val recentDestinations: List<ExploreLocationSelectionDto> = emptyList(),
)

@Singleton
class AndroidExploreDestinationStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ExploreDestinationStore {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun loadActiveDestination(): LocationSelection? = readDraft().activeDestination?.toDomain()

    override suspend fun saveActiveDestination(selection: LocationSelection) {
        writeDraft { draft -> draft.copy(activeDestination = selection.toDto()) }
    }

    override suspend fun clearActiveDestination() {
        writeDraft { draft -> draft.copy(activeDestination = null) }
    }

    override suspend fun loadRecentDestinations(): List<LocationSelection> = readDraft().recentDestinations.map { it.toDomain() }

    override suspend fun addRecentDestination(selection: LocationSelection) {
        writeDraft { draft ->
            val deduped = draft.recentDestinations.filterNot { it.label == selection.label }
            draft.copy(recentDestinations = (listOf(selection.toDto()) + deduped).take(MAX_RECENT_DESTINATIONS))
        }
    }

    private suspend fun readDraft(): ExploreDestinationDraftDto {
        val raw = context.exploreDestinationDataStore.data.first()[DRAFT_KEY] ?: return ExploreDestinationDraftDto()
        return runCatching { json.decodeFromString<ExploreDestinationDraftDto>(raw) }.getOrDefault(ExploreDestinationDraftDto())
    }

    private suspend fun writeDraft(transform: (ExploreDestinationDraftDto) -> ExploreDestinationDraftDto) {
        context.exploreDestinationDataStore.edit { prefs ->
            val current = prefs[DRAFT_KEY]?.let {
                runCatching { json.decodeFromString<ExploreDestinationDraftDto>(it) }.getOrDefault(ExploreDestinationDraftDto())
            } ?: ExploreDestinationDraftDto()
            prefs[DRAFT_KEY] = json.encodeToString(transform(current))
        }
    }

    companion object {
        private val DRAFT_KEY = stringPreferencesKey("explore_destination_draft")
        private const val MAX_RECENT_DESTINATIONS = 5
    }
}

private fun LocationSelection.toDto() = ExploreLocationSelectionDto(
    label = label,
    latitude = geo?.latitude,
    longitude = geo?.longitude,
    geohash = geohash,
    city = city,
    state = state,
    country = country,
    postalCode = postalCode,
    timezone = timezone,
    source = source.name,
    accuracyCategory = accuracyCategory.name,
)

private fun ExploreLocationSelectionDto.toDomain(): LocationSelection {
    val resolvedGeo = if (latitude != null && longitude != null) GeoLocation(latitude, longitude) else null
    return LocationSelection(
        label = label,
        geo = resolvedGeo,
        geohash = geohash,
        city = city,
        state = state,
        country = country,
        postalCode = postalCode,
        timezone = timezone,
        source = runCatching { LocationSource.valueOf(source) }.getOrDefault(LocationSource.MANUAL),
        accuracyCategory = runCatching { LocationAccuracyCategory.valueOf(accuracyCategory) }
            .getOrDefault(LocationAccuracyCategory.UNKNOWN),
    )
}
