package com.localbuzz.app.feature.saved

import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.Special

enum class SavedTab { EVENTS, SPECIALS, BUSINESSES }

enum class EventSortOption(val label: String) { SOONEST("Soonest"), RECENTLY_SAVED("Recently saved"), NEAREST("Nearest") }
enum class SpecialSortOption(val label: String) { EXPIRING_SOON("Expiring soon"), RECENTLY_SAVED("Recently saved"), NEAREST("Nearest") }
enum class BusinessSortOption(val label: String) { RECENTLY_SAVED("Recently saved"), NEAREST("Nearest"), NAME("Name") }

/** One resolved row for the saved list — [Unavailable] covers both "removed
 * entirely" and "no longer readable" (draft/unpublished/removed status, or
 * an inaccessible business), per `DETAIL_SCREENS.md`'s documented strategy:
 * cancelled/expired content stays readable and visually flagged by its own
 * screen, so reaching [Unavailable] here specifically means the document is
 * gone or otherwise off-limits, not just cancelled/expired. */
sealed interface SavedEntry {
    val savedItem: SavedItem

    data class EventEntry(override val savedItem: SavedItem, val event: Event, val distanceMiles: Double?) : SavedEntry
    data class SpecialEntry(override val savedItem: SavedItem, val special: Special, val businessName: String?, val distanceMiles: Double?) : SavedEntry
    data class BusinessEntry(override val savedItem: SavedItem, val business: Business, val distanceMiles: Double?) : SavedEntry
    data class Unavailable(override val savedItem: SavedItem) : SavedEntry
}

data class SavedUiState(
    val isLoading: Boolean = true,
    val selectedTab: SavedTab = SavedTab.EVENTS,
    val eventSort: EventSortOption = EventSortOption.SOONEST,
    val specialSort: SpecialSortOption = SpecialSortOption.EXPIRING_SOON,
    val businessSort: BusinessSortOption = BusinessSortOption.RECENTLY_SAVED,
    val events: List<SavedEntry> = emptyList(),
    val specials: List<SavedEntry> = emptyList(),
    val businesses: List<SavedEntry> = emptyList(),
    val pendingUnsaveIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val transientMessage: String? = null,
)

sealed interface SavedUiAction {
    data class SelectTab(val tab: SavedTab) : SavedUiAction
    data class ChangeEventSort(val sort: EventSortOption) : SavedUiAction
    data class ChangeSpecialSort(val sort: SpecialSortOption) : SavedUiAction
    data class ChangeBusinessSort(val sort: BusinessSortOption) : SavedUiAction
    data class Unsave(val entry: SavedEntry) : SavedUiAction
    data object Retry : SavedUiAction
    data object TransientMessageShown : SavedUiAction
}
