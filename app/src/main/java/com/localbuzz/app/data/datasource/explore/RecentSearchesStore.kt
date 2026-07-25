package com.localbuzz.app.data.datasource.explore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.RecentSearchEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.exploreRecentSearchesDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "explore_recent_searches")

/** Local-only search history -- never stores exact residential coordinates,
 * only search text, an approximate destination label, the selected result
 * type, and a timestamp (`RecentSearchEntry`'s doc comment). */
interface RecentSearchesStore {
    suspend fun loadRecentSearches(): List<RecentSearchEntry>
    suspend fun addRecentSearch(searchText: String, destinationLabel: String?, resultType: ExploreResultType?)
    suspend fun removeRecentSearch(id: String)
    suspend fun clearRecentSearches()
}

@Serializable
private data class RecentSearchEntryDto(
    val id: String,
    val searchText: String,
    val destinationLabel: String? = null,
    val resultType: String? = null,
    val timestampEpochMillis: Long,
)

@Serializable
private data class RecentSearchesDraftDto(val entries: List<RecentSearchEntryDto> = emptyList())

@Singleton
class AndroidRecentSearchesStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : RecentSearchesStore {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun loadRecentSearches(): List<RecentSearchEntry> = readDraft().entries.map { it.toDomain() }

    override suspend fun addRecentSearch(searchText: String, destinationLabel: String?, resultType: ExploreResultType?) {
        val trimmed = searchText.trim()
        if (trimmed.isEmpty()) return
        writeDraft { draft ->
            val deduped = draft.entries.filterNot {
                it.searchText.equals(trimmed, ignoreCase = true) && it.resultType == resultType?.name
            }
            val entry = RecentSearchEntryDto(
                id = UUID.randomUUID().toString(),
                searchText = trimmed,
                destinationLabel = destinationLabel,
                resultType = resultType?.name,
                timestampEpochMillis = Instant.now().toEpochMilli(),
            )
            draft.copy(entries = (listOf(entry) + deduped).take(RecentSearchEntry.MAX_ENTRIES))
        }
    }

    override suspend fun removeRecentSearch(id: String) {
        writeDraft { draft -> draft.copy(entries = draft.entries.filterNot { it.id == id }) }
    }

    override suspend fun clearRecentSearches() {
        writeDraft { RecentSearchesDraftDto() }
    }

    private suspend fun readDraft(): RecentSearchesDraftDto {
        val raw = context.exploreRecentSearchesDataStore.data.first()[DRAFT_KEY] ?: return RecentSearchesDraftDto()
        return runCatching { json.decodeFromString<RecentSearchesDraftDto>(raw) }.getOrDefault(RecentSearchesDraftDto())
    }

    private suspend fun writeDraft(transform: (RecentSearchesDraftDto) -> RecentSearchesDraftDto) {
        context.exploreRecentSearchesDataStore.edit { prefs ->
            val current = prefs[DRAFT_KEY]?.let {
                runCatching { json.decodeFromString<RecentSearchesDraftDto>(it) }.getOrDefault(RecentSearchesDraftDto())
            } ?: RecentSearchesDraftDto()
            prefs[DRAFT_KEY] = json.encodeToString(transform(current))
        }
    }

    companion object {
        private val DRAFT_KEY = stringPreferencesKey("explore_recent_searches_draft")
    }
}

private fun RecentSearchEntryDto.toDomain() = RecentSearchEntry(
    id = id,
    searchText = searchText,
    destinationLabel = destinationLabel,
    resultType = resultType?.let { name -> ExploreResultType.entries.firstOrNull { it.name == name } },
    timestamp = Instant.ofEpochMilli(timestampEpochMillis),
)
