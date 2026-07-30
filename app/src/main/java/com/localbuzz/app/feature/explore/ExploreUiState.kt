package com.localbuzz.app.feature.explore

import androidx.annotation.StringRes
import com.localbuzz.app.R
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.usecase.explore.ExploreDateFilter
import com.localbuzz.app.domain.usecase.explore.ExploreFilters
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.ExploreSortOption
import com.localbuzz.app.domain.usecase.explore.RecentSearchEntry
import com.localbuzz.app.feature.home.model.FeedItem
import java.util.TimeZone

enum class ExploreDisplayMode { LIST, MAP }

/** APP_SPEC.md §4.1-style quick shortcuts, surfaced on the landing screen. */
enum class ExploreShortcut(@param:StringRes val labelRes: Int) {
    TODAY(R.string.explore_shortcut_today),
    TOMORROW(R.string.explore_shortcut_tomorrow),
    WEEKEND(R.string.explore_shortcut_weekend),
    FREE(R.string.explore_shortcut_free),
    FAMILY(R.string.explore_shortcut_family),
}

/** A fixed, honest suggestion list -- not personalized, not fabricated
 * "trending" copy; ids match [com.localbuzz.app.domain.model.EventCategory.value]
 * so selecting one sets [ExploreFilters.category] directly. */
data class ExploreCategorySuggestion(val id: String, val label: String)

val EXPLORE_SUGGESTED_CATEGORIES = listOf(
    ExploreCategorySuggestion("food", "Food & Drink"),
    ExploreCategorySuggestion("live_music", "Live Music"),
    ExploreCategorySuggestion("family", "Family"),
    ExploreCategorySuggestion("nightlife", "Nightlife"),
    ExploreCategorySuggestion("arts_culture", "Arts"),
    ExploreCategorySuggestion("outdoors", "Outdoors"),
    ExploreCategorySuggestion("community", "Community"),
    ExploreCategorySuggestion("shopping", "Sales & Deals"),
)

data class ExploreActiveLocationUi(
    val label: String,
    val source: LocationSource,
    val accuracyCategory: LocationAccuracyCategory,
    val isDefault: Boolean,
    /** Nullable for the same reason [LocationSelection.geo] is -- a deferred or ungeocodable manual entry. Added so business discovery (`ExploreDiscoverBusinessesPrompt`) can seed its own search from Explore's current location without re-resolving it. */
    val geo: GeoLocation? = null,
)

data class ExploreDestinationSheetUi(
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<LocationSelection> = emptyList(),
    val recentDestinations: List<LocationSelection> = emptyList(),
    val isFetchingDeviceLocation: Boolean = false,
    val showManualEntry: Boolean = false,
    val manualCity: String = "",
    val manualState: String = "",
    val manualCountry: String = "",
    val manualPostalCode: String = "",
    val errorMessage: String? = null,
)

sealed interface ExploreResultsStatus {
    data object InitialLoading : ExploreResultsStatus
    data class Content(val items: List<FeedItem>, val hasMore: Boolean, val isLoadingMore: Boolean) : ExploreResultsStatus
    data object Empty : ExploreResultsStatus
    data class Error(val message: String) : ExploreResultsStatus
}

enum class ExploreOfflineState { ONLINE_FRESH, ONLINE_REFRESHING, OFFLINE_CACHED, OFFLINE_NO_CACHE }

data class ExploreUiState(
    val isSignedIn: Boolean = false,
    val isInitialLoading: Boolean = true,
    val searchQuery: String = "",
    val activeLocation: ExploreActiveLocationUi? = null,
    val activeTimezoneId: String = TimeZone.getDefault().id,
    val filters: ExploreFilters = ExploreFilters(),
    val sort: ExploreSortOption = ExploreSortOption.RECOMMENDED,
    val displayMode: ExploreDisplayMode = ExploreDisplayMode.LIST,
    val hasSearched: Boolean = false,
    val resultsStatus: ExploreResultsStatus = ExploreResultsStatus.Empty,
    val offlineState: ExploreOfflineState = ExploreOfflineState.ONLINE_FRESH,
    val recentSearches: List<RecentSearchEntry> = emptyList(),
    val trendingNearby: List<FeedItem> = emptyList(),
    val isTrendingLoading: Boolean = false,
    val savedItemIds: Set<String> = emptySet(),
    val pendingSaveIds: Set<String> = emptySet(),
    val selectedMapItemId: String? = null,
    val isFiltersScreenOpen: Boolean = false,
    val isSortMenuOpen: Boolean = false,
    val isDestinationSheetOpen: Boolean = false,
    val destinationSheet: ExploreDestinationSheetUi = ExploreDestinationSheetUi(),
    val errorMessage: String? = null,
    val transientMessage: String? = null,
) {
    val availableSortOptions: List<ExploreSortOption> get() = ExploreSortOption.availableFor(filters.resultTypes)
}

sealed interface ExploreUiAction {
    data class SearchQueryChanged(val value: String) : ExploreUiAction
    data class SearchSubmitted(val value: String) : ExploreUiAction
    data class RecentSearchSelected(val entry: RecentSearchEntry) : ExploreUiAction
    data class RecentSearchRemoved(val id: String) : ExploreUiAction
    data object RecentSearchHistoryCleared : ExploreUiAction
    data class ShortcutSelected(val shortcut: ExploreShortcut) : ExploreUiAction
    data class CategorySuggestionSelected(val categoryId: String) : ExploreUiAction

    data object FiltersScreenOpened : ExploreUiAction
    data object FiltersScreenDismissed : ExploreUiAction
    data class FiltersApplied(val filters: ExploreFilters) : ExploreUiAction
    data object FiltersCleared : ExploreUiAction

    data object SortMenuOpened : ExploreUiAction
    data object SortMenuDismissed : ExploreUiAction
    data class SortSelected(val option: ExploreSortOption) : ExploreUiAction

    data class DisplayModeChanged(val mode: ExploreDisplayMode) : ExploreUiAction
    data class MarkerSelected(val itemId: String?) : ExploreUiAction

    /** Map mode's "Search this area" -- re-runs the search centered on the
     * panned/zoomed map viewport without changing the user's chosen
     * destination or default location. */
    data class SearchThisArea(val latitude: Double, val longitude: Double) : ExploreUiAction

    data object DestinationSheetOpened : ExploreUiAction
    data object DestinationSheetDismissed : ExploreUiAction
    data object UseCurrentLocation : ExploreUiAction
    data class DestinationSearchQueryChanged(val value: String) : ExploreUiAction
    data class DestinationSelected(val selection: LocationSelection) : ExploreUiAction
    data object ShowManualDestinationEntry : ExploreUiAction
    data class ManualDestinationCityChanged(val value: String) : ExploreUiAction
    data class ManualDestinationStateChanged(val value: String) : ExploreUiAction
    data class ManualDestinationCountryChanged(val value: String) : ExploreUiAction
    data class ManualDestinationPostalCodeChanged(val value: String) : ExploreUiAction
    data object SubmitManualDestination : ExploreUiAction
    data object ClearDestinationToDefault : ExploreUiAction
    data object SetDestinationAsDefault : ExploreUiAction

    data class OpenEvent(val eventId: String) : ExploreUiAction
    data class OpenSpecial(val specialId: String) : ExploreUiAction
    data class OpenBusiness(val businessId: String) : ExploreUiAction
    data class SaveItem(val entityType: SavedItemEntityType, val entityId: String) : ExploreUiAction
    data class UnsaveItem(val entityType: SavedItemEntityType, val entityId: String) : ExploreUiAction
    data class ShareItem(val entityType: SavedItemEntityType) : ExploreUiAction
    data class OpenDirections(val entityType: SavedItemEntityType) : ExploreUiAction

    data object LoadMore : ExploreUiAction
    data object Retry : ExploreUiAction

    data object ErrorMessageShown : ExploreUiAction
    data object TransientMessageShown : ExploreUiAction
}

internal fun LocationSelection.toActiveLocationUi(isDefault: Boolean) =
    ExploreActiveLocationUi(label = label, source = source, accuracyCategory = accuracyCategory, isDefault = isDefault, geo = geo)

internal fun ExploreShortcut.toFilters(base: ExploreFilters): ExploreFilters = when (this) {
    ExploreShortcut.TODAY -> base.copy(dateFilter = ExploreDateFilter.Today)
    ExploreShortcut.TOMORROW -> base.copy(dateFilter = ExploreDateFilter.Tomorrow)
    ExploreShortcut.WEEKEND -> base.copy(dateFilter = ExploreDateFilter.Weekend)
    ExploreShortcut.FREE -> base.copy(priceFilter = com.localbuzz.app.domain.usecase.explore.ExplorePriceFilter.Free)
    ExploreShortcut.FAMILY -> base.copy(
        familyFriendlyOnly = true,
        resultTypes = setOf(ExploreResultType.EVENTS),
    )
}
