package com.localbuzz.app.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.datasource.eventdiscovery.LocationDiscoveryTrigger
import com.localbuzz.app.data.datasource.explore.RecentSearchesStore
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.domain.usecase.explore.ExploreDestinationController
import com.localbuzz.app.domain.usecase.explore.ExploreFilters
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.ExploreResultsBuilder
import com.localbuzz.app.domain.usecase.explore.ExploreResultsOutcome
import com.localbuzz.app.domain.usecase.explore.ExploreSearchBundle
import com.localbuzz.app.domain.usecase.explore.ExploreSearchQuery
import com.localbuzz.app.domain.usecase.explore.ExploreSortOption
import com.localbuzz.app.domain.usecase.explore.RecentSearchEntry
import com.localbuzz.app.domain.usecase.explore.SearchAndFilterExploreResultsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

/**
 * Explore's coordinator ViewModel -- combines [ExploreDestinationController]
 * (destination selection, kept independent of Home's own location store),
 * [SearchAndFilterExploreResultsUseCase] (network fetch + filter + sort),
 * and [ExploreResultsBuilder] (pure re-filter/re-sort with no new fetch)
 * rather than owning that logic itself, mirroring `HomeViewModel`'s
 * "combine section use cases" shape (`HOME_FEED.md`).
 */
@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val savedItemRepository: SavedItemRepository,
    private val destinationController: ExploreDestinationController,
    private val recentSearchesStore: RecentSearchesStore,
    private val searchAndFilterExploreResultsUseCase: SearchAndFilterExploreResultsUseCase,
    private val analyticsLogger: AnalyticsLogger,
    private val locationDiscoveryTrigger: LocationDiscoveryTrigger,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    /** Restored once at construction time -- survives process recreation,
     * not just in-app navigation (`ExploreStateHandleStore`'s doc comment).
     * `APP_SPEC.md`/this chunk's "state restoration after navigation and
     * process recreation" requirement for Filters. */
    private val restored = ExploreStateHandleStore.restore(savedStateHandle)

    private val _uiState = MutableStateFlow(
        ExploreUiState(
            isSignedIn = uid != null,
            searchQuery = restored?.searchQuery ?: "",
            filters = restored?.filters ?: ExploreFilters(),
            sort = restored?.sort ?: ExploreSortOption.RECOMMENDED,
            displayMode = restored?.displayMode ?: ExploreDisplayMode.LIST,
            hasSearched = restored != null,
        ),
    )
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private var effectiveLocation: LocationSelection? = null
    private var effectiveZone: ZoneId = ZoneId.systemDefault()

    /** The last successfully-fetched raw batch, kept so a sort/text-only
     * change can be re-applied locally without a new Firestore query --
     * see [ExploreResultsBuilder]'s doc comment. */
    private var lastBundle: ExploreSearchBundle? = null
    private var lastQuery: ExploreSearchQuery? = null
    private var searchJob: Job? = null
    private var destinationSearchJob: Job? = null

    init {
        observeSavedItems()
        viewModelScope.launch { initialize() }
    }

    fun onAction(action: ExploreUiAction) {
        when (action) {
            is ExploreUiAction.SearchQueryChanged -> _uiState.update { it.copy(searchQuery = action.value) }
            is ExploreUiAction.SearchSubmitted -> submitSearch(action.value)
            is ExploreUiAction.RecentSearchSelected -> selectRecentSearch(action.entry)
            is ExploreUiAction.RecentSearchRemoved -> removeRecentSearch(action.id)
            ExploreUiAction.RecentSearchHistoryCleared -> clearRecentSearches()
            is ExploreUiAction.ShortcutSelected -> applyShortcut(action.shortcut)
            is ExploreUiAction.CategorySuggestionSelected -> applyCategorySuggestion(action.categoryId)

            ExploreUiAction.FiltersScreenOpened -> _uiState.update { it.copy(isFiltersScreenOpen = true) }
            ExploreUiAction.FiltersScreenDismissed -> _uiState.update { it.copy(isFiltersScreenOpen = false) }
            is ExploreUiAction.FiltersApplied -> applyFilters(action.filters)
            ExploreUiAction.FiltersCleared -> applyFilters(ExploreFilters())

            ExploreUiAction.SortMenuOpened -> _uiState.update { it.copy(isSortMenuOpen = true) }
            ExploreUiAction.SortMenuDismissed -> _uiState.update { it.copy(isSortMenuOpen = false) }
            is ExploreUiAction.SortSelected -> applySort(action.option)

            is ExploreUiAction.DisplayModeChanged -> {
                _uiState.update { it.copy(displayMode = action.mode) }
                persistState()
            }
            is ExploreUiAction.MarkerSelected -> _uiState.update { it.copy(selectedMapItemId = action.itemId) }
            is ExploreUiAction.SearchThisArea -> viewModelScope.launch {
                runFullSearch(com.localbuzz.app.domain.model.GeoLocation(action.latitude, action.longitude))
            }

            ExploreUiAction.DestinationSheetOpened -> openDestinationSheet()
            ExploreUiAction.DestinationSheetDismissed -> _uiState.update { it.copy(isDestinationSheetOpen = false) }
            ExploreUiAction.UseCurrentLocation -> useCurrentLocation()
            is ExploreUiAction.DestinationSearchQueryChanged -> onDestinationSearchQueryChanged(action.value)
            is ExploreUiAction.DestinationSelected -> selectDestination(action.selection)
            ExploreUiAction.ShowManualDestinationEntry -> _uiState.update {
                it.copy(destinationSheet = it.destinationSheet.copy(showManualEntry = true))
            }
            is ExploreUiAction.ManualDestinationCityChanged -> _uiState.update {
                it.copy(destinationSheet = it.destinationSheet.copy(manualCity = action.value))
            }
            is ExploreUiAction.ManualDestinationStateChanged -> _uiState.update {
                it.copy(destinationSheet = it.destinationSheet.copy(manualState = action.value))
            }
            is ExploreUiAction.ManualDestinationCountryChanged -> _uiState.update {
                it.copy(destinationSheet = it.destinationSheet.copy(manualCountry = action.value))
            }
            is ExploreUiAction.ManualDestinationPostalCodeChanged -> _uiState.update {
                it.copy(destinationSheet = it.destinationSheet.copy(manualPostalCode = action.value))
            }
            ExploreUiAction.SubmitManualDestination -> submitManualDestination()
            ExploreUiAction.ClearDestinationToDefault -> clearDestinationToDefault()
            ExploreUiAction.SetDestinationAsDefault -> setDestinationAsDefault()

            is ExploreUiAction.OpenEvent ->
                analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "event", "surface" to "explore"))
            is ExploreUiAction.OpenSpecial ->
                analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "special", "surface" to "explore"))
            is ExploreUiAction.OpenBusiness ->
                analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "business", "surface" to "explore"))
            is ExploreUiAction.SaveItem -> saveItem(action.entityType, action.entityId)
            is ExploreUiAction.UnsaveItem -> unsaveItem(action.entityType, action.entityId)
            is ExploreUiAction.ShareItem ->
                analyticsLogger.logEvent("content_shared", mapOf("content_type" to action.entityType.value, "surface" to "explore"))
            is ExploreUiAction.OpenDirections ->
                analyticsLogger.logEvent("directions_opened", mapOf("content_type" to action.entityType.value, "surface" to "explore"))

            ExploreUiAction.LoadMore -> loadMore()
            ExploreUiAction.Retry -> retry()

            ExploreUiAction.ErrorMessageShown -> _uiState.update { it.copy(errorMessage = null) }
            ExploreUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    // ---- Initialization ----

    private suspend fun initialize() {
        val storedDestination = destinationController.activeDestination()
        val destination = storedDestination ?: defaultLocationFallback()
        val isDefault = storedDestination == null && destination != null
        applyLocationInternals(destination)
        _uiState.update {
            it.copy(activeLocation = destination?.toActiveLocationUi(isDefault), isInitialLoading = false)
        }
        loadRecentSearches()
        loadTrendingNearby()
        if (restored != null) runFullSearch()
    }

    private fun persistState() {
        val state = uiState.value
        ExploreStateHandleStore.save(savedStateHandle, state.searchQuery, state.filters, state.sort, state.displayMode)
    }

    private suspend fun defaultLocationFallback(): LocationSelection? {
        val currentUid = uid ?: return null
        return when (val result = userRepository.getPrivateProfile(currentUid)) {
            is DomainResult.Success -> result.value.toLocationSelectionOrNull()
            is DomainResult.Failure -> null
        }
    }

    private fun applyLocationInternals(selection: LocationSelection?) {
        effectiveLocation = selection
        effectiveZone = selection?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        _uiState.update { it.copy(activeTimezoneId = effectiveZone.id) }
        triggerWeeklyDiscoveryIfNeeded(selection)
    }

    /** Fire-and-forget -- see [LocationDiscoveryTrigger]'s doc comment. Never awaited, never lets a slow/failed Gemini call delay or fail the destination-open flow that reaches here. */
    private fun triggerWeeklyDiscoveryIfNeeded(selection: LocationSelection?) {
        val geo = selection?.geo ?: return
        viewModelScope.launch { locationDiscoveryTrigger.maybeTriggerWeeklyDiscovery(selection.label, geo) }
    }

    private suspend fun loadRecentSearches() {
        _uiState.update { it.copy(recentSearches = recentSearchesStore.loadRecentSearches()) }
    }

    private fun loadTrendingNearby() {
        val geo = effectiveLocation?.geo ?: run {
            _uiState.update { it.copy(trendingNearby = emptyList(), isTrendingLoading = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTrendingLoading = true) }
            val query = ExploreSearchQuery(
                searchText = "",
                filters = ExploreFilters(),
                sort = ExploreSortOption.MOST_POPULAR,
                center = geo,
                limitPerType = TRENDING_LIMIT_PER_TYPE,
            )
            val result = searchAndFilterExploreResultsUseCase(query, effectiveZone)
            _uiState.update {
                it.copy(isTrendingLoading = false, trendingNearby = result.outcome.items.take(TRENDING_DISPLAY_COUNT))
            }
        }
    }

    // ---- Search ----

    private fun submitSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query, hasSearched = true) }
        persistState()
        analyticsLogger.logEvent("explore_searched")
        viewModelScope.launch {
            if (query.isNotBlank()) {
                recentSearchesStore.addRecentSearch(query, effectiveLocation?.label, soleResultTypeOrNull())
                loadRecentSearches()
            }
            if (lastBundle == null) runFullSearch() else reapplyLocalFilters()
        }
    }

    private fun selectRecentSearch(entry: RecentSearchEntry) {
        val filters = entry.resultType?.let { type -> uiState.value.filters.copy(resultTypes = setOf(type)) }
            ?: uiState.value.filters
        _uiState.update { it.copy(searchQuery = entry.searchText) }
        applyFilters(filters)
    }

    private fun removeRecentSearch(id: String) {
        viewModelScope.launch {
            recentSearchesStore.removeRecentSearch(id)
            loadRecentSearches()
        }
    }

    private fun clearRecentSearches() {
        viewModelScope.launch {
            recentSearchesStore.clearRecentSearches()
            loadRecentSearches()
        }
    }

    private fun applyShortcut(shortcut: ExploreShortcut) {
        analyticsLogger.logEvent("explore_shortcut_selected", mapOf("shortcut" to shortcut.name))
        applyFilters(shortcut.toFilters(uiState.value.filters))
    }

    private fun applyCategorySuggestion(categoryId: String) {
        applyFilters(uiState.value.filters.copy(category = categoryId))
    }

    private fun applyFilters(filters: ExploreFilters) {
        val previous = uiState.value.filters
        val needsRefetch = previous.resultTypes != filters.resultTypes ||
            previous.category != filters.category ||
            previous.radiusMiles != filters.radiusMiles
        val availableSort = ExploreSortOption.availableFor(filters.resultTypes)
        val sort = if (uiState.value.sort in availableSort) uiState.value.sort else availableSort.first()
        _uiState.update { it.copy(filters = filters, sort = sort, isFiltersScreenOpen = false, hasSearched = true) }
        persistState()
        viewModelScope.launch {
            if (needsRefetch || lastBundle == null) runFullSearch() else reapplyLocalFilters()
        }
    }

    private fun applySort(option: ExploreSortOption) {
        _uiState.update { it.copy(sort = option, isSortMenuOpen = false) }
        persistState()
        viewModelScope.launch { reapplyLocalFilters() }
    }

    private fun soleResultTypeOrNull(): ExploreResultType? = uiState.value.filters.resultTypes.singleOrNull()

    private suspend fun runFullSearch(overrideCenter: com.localbuzz.app.domain.model.GeoLocation? = null) {
        val geo = overrideCenter ?: effectiveLocation?.geo
        if (geo == null) {
            _uiState.update {
                it.copy(
                    resultsStatus = ExploreResultsStatus.Error("Choose a location to search."),
                    offlineState = ExploreOfflineState.ONLINE_FRESH,
                )
            }
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val hadContent = uiState.value.resultsStatus is ExploreResultsStatus.Content
            _uiState.update {
                it.copy(
                    resultsStatus = if (hadContent) it.resultsStatus else ExploreResultsStatus.InitialLoading,
                    offlineState = if (it.offlineState == ExploreOfflineState.OFFLINE_CACHED ||
                        it.offlineState == ExploreOfflineState.OFFLINE_NO_CACHE
                    ) {
                        it.offlineState
                    } else {
                        ExploreOfflineState.ONLINE_REFRESHING
                    },
                )
            }
            val query = ExploreSearchQuery(
                searchText = uiState.value.searchQuery,
                filters = uiState.value.filters,
                sort = uiState.value.sort,
                center = geo,
                limitPerType = ExploreSearchQuery.DEFAULT_LIMIT_PER_TYPE,
            )
            val result = searchAndFilterExploreResultsUseCase(query, effectiveZone)
            lastBundle = result.bundle
            lastQuery = query
            applyOutcome(result.outcome, hadContentBefore = hadContent)
        }
    }

    /** Re-derives results from [lastBundle] with no new Firestore query --
     * only valid when nothing that affects *what was fetched* (location,
     * result types, category, radius) changed since that fetch. */
    private suspend fun reapplyLocalFilters() {
        val bundle = lastBundle
        val query = lastQuery
        if (bundle == null || query == null) {
            runFullSearch()
            return
        }
        val updatedQuery = query.copy(
            searchText = uiState.value.searchQuery,
            filters = uiState.value.filters,
            sort = uiState.value.sort,
            limitPerType = ExploreSearchQuery.DEFAULT_LIMIT_PER_TYPE,
        )
        lastQuery = updatedQuery
        val outcome = ExploreResultsBuilder.build(bundle, updatedQuery, effectiveZone, clock)
        applyOutcome(outcome, hadContentBefore = uiState.value.resultsStatus is ExploreResultsStatus.Content)
    }

    private fun applyOutcome(outcome: ExploreResultsOutcome, hadContentBefore: Boolean) {
        val offlineState = when {
            !outcome.anySucceeded && hadContentBefore -> ExploreOfflineState.OFFLINE_CACHED
            !outcome.anySucceeded && !hadContentBefore -> ExploreOfflineState.OFFLINE_NO_CACHE
            outcome.anyFromCache -> ExploreOfflineState.OFFLINE_CACHED
            else -> ExploreOfflineState.ONLINE_FRESH
        }
        val status = when {
            outcome.anySucceeded && outcome.items.isNotEmpty() ->
                ExploreResultsStatus.Content(outcome.items, hasMore = outcome.hasAnyMore, isLoadingMore = false)
            outcome.anySucceeded -> ExploreResultsStatus.Empty
            hadContentBefore -> uiState.value.resultsStatus
            else -> ExploreResultsStatus.Error(outcome.firstError?.toExploreErrorMessage() ?: "Couldn't load results. Check your connection and try again.")
        }
        _uiState.update { it.copy(resultsStatus = status, offlineState = offlineState) }
    }

    private fun loadMore() {
        val query = lastQuery ?: return
        val current = uiState.value.resultsStatus as? ExploreResultsStatus.Content ?: return
        if (current.isLoadingMore || !current.hasMore) return
        _uiState.update { it.copy(resultsStatus = current.copy(isLoadingMore = true)) }
        viewModelScope.launch {
            val newLimit = (query.limitPerType + ExploreSearchQuery.PAGE_STEP).coerceAtMost(ExploreSearchQuery.MAX_LIMIT_PER_TYPE)
            val nextQuery = query.copy(limitPerType = newLimit)
            val result = searchAndFilterExploreResultsUseCase(nextQuery, effectiveZone)
            lastBundle = result.bundle
            lastQuery = nextQuery
            applyOutcome(result.outcome, hadContentBefore = true)
        }
    }

    private fun retry() {
        viewModelScope.launch { runFullSearch() }
    }

    // ---- Saved items ----

    private fun observeSavedItems() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            savedItemRepository.observeSavedItems(currentUid).collect { result ->
                if (result is DomainResult.Success) {
                    val ids = result.value.map { FirestorePaths.savedItemId(it.entityType.value, it.entityId) }.toSet()
                    _uiState.update { it.copy(savedItemIds = ids) }
                }
            }
        }
    }

    private fun saveItem(entityType: SavedItemEntityType, entityId: String) {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(transientMessage = "Sign in to save items.") }
            return
        }
        val itemId = FirestorePaths.savedItemId(entityType.value, entityId)
        if (itemId in uiState.value.pendingSaveIds) return
        _uiState.update { it.copy(savedItemIds = it.savedItemIds + itemId, pendingSaveIds = it.pendingSaveIds + itemId) }
        viewModelScope.launch {
            val result = savedItemRepository.saveItem(currentUid, entityType, entityId)
            _uiState.update { it.copy(pendingSaveIds = it.pendingSaveIds - itemId) }
            when (result) {
                is DomainResult.Success ->
                    analyticsLogger.logEvent("content_saved", mapOf("content_type" to entityType.value, "surface" to "explore"))
                is DomainResult.Failure -> _uiState.update {
                    it.copy(savedItemIds = it.savedItemIds - itemId, transientMessage = "Couldn't save -- try again.")
                }
            }
        }
    }

    private fun unsaveItem(entityType: SavedItemEntityType, entityId: String) {
        val currentUid = uid ?: return
        val itemId = FirestorePaths.savedItemId(entityType.value, entityId)
        if (itemId in uiState.value.pendingSaveIds) return
        _uiState.update { it.copy(savedItemIds = it.savedItemIds - itemId, pendingSaveIds = it.pendingSaveIds + itemId) }
        viewModelScope.launch {
            val result = savedItemRepository.unsaveItem(currentUid, entityType, entityId)
            _uiState.update { it.copy(pendingSaveIds = it.pendingSaveIds - itemId) }
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(savedItemIds = it.savedItemIds + itemId, transientMessage = "Couldn't remove -- try again.") }
            }
        }
    }

    // ---- Destination ----

    private fun openDestinationSheet() {
        viewModelScope.launch {
            val recents = destinationController.recentDestinations()
            _uiState.update {
                it.copy(
                    isDestinationSheetOpen = true,
                    destinationSheet = it.destinationSheet.copy(recentDestinations = recents, errorMessage = null),
                )
            }
        }
    }

    private fun useCurrentLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(destinationSheet = it.destinationSheet.copy(isFetchingDeviceLocation = true, errorMessage = null)) }
            when (val result = destinationController.useCurrentLocation()) {
                is LocationFetchResult.Success -> applySelectedDestination(result.selection)
                LocationFetchResult.PermissionDenied -> destinationError("Location permission is needed to use your current location.")
                LocationFetchResult.PermissionDeniedPermanently -> destinationError(
                    "Location access is turned off for LocalBuzz. Enable it in Settings, or search for a city instead.",
                )
                LocationFetchResult.ServicesDisabled -> destinationError("Turn on location services, or search for a city instead.")
                LocationFetchResult.Unavailable -> destinationError("Couldn't determine your location. Try searching for a city instead.")
                LocationFetchResult.Timeout -> destinationError("That took too long. Try again or search for a city.")
            }
        }
    }

    private fun destinationError(message: String) {
        _uiState.update { it.copy(destinationSheet = it.destinationSheet.copy(isFetchingDeviceLocation = false, errorMessage = message)) }
    }

    private fun onDestinationSearchQueryChanged(query: String) {
        _uiState.update { it.copy(destinationSheet = it.destinationSheet.copy(searchQuery = query)) }
        destinationSearchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(destinationSheet = it.destinationSheet.copy(searchResults = emptyList(), isSearching = false)) }
            return
        }
        destinationSearchJob = viewModelScope.launch {
            delay(DESTINATION_SEARCH_DEBOUNCE_MS)
            _uiState.update { it.copy(destinationSheet = it.destinationSheet.copy(isSearching = true)) }
            when (val result = destinationController.search(query)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(destinationSheet = it.destinationSheet.copy(isSearching = false, searchResults = result.value))
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(destinationSheet = it.destinationSheet.copy(isSearching = false, errorMessage = "Couldn't search right now."))
                }
            }
        }
    }

    private fun selectDestination(selection: LocationSelection) {
        viewModelScope.launch {
            destinationController.selectDestination(selection)
            applySelectedDestination(selection)
        }
    }

    private fun submitManualDestination() {
        val sheet = uiState.value.destinationSheet
        if (sheet.manualCity.isBlank() || sheet.manualCountry.isBlank()) {
            _uiState.update { it.copy(destinationSheet = it.destinationSheet.copy(errorMessage = "Enter at least a city and country.")) }
            return
        }
        viewModelScope.launch {
            val selection = destinationController.resolveManual(
                sheet.manualCity.trim(),
                sheet.manualState.trim().ifBlank { null },
                sheet.manualCountry.trim(),
                sheet.manualPostalCode.trim().ifBlank { null },
            )
            applySelectedDestination(selection)
        }
    }

    private fun clearDestinationToDefault() {
        viewModelScope.launch {
            val fallback = defaultLocationFallback()
            destinationController.clearToDefault(fallback)
            applyLocationInternals(fallback)
            _uiState.update {
                it.copy(activeLocation = fallback?.toActiveLocationUi(isDefault = true), isDestinationSheetOpen = false)
            }
            runFullSearch()
            loadTrendingNearby()
        }
    }

    private fun setDestinationAsDefault() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            when (destinationController.setAsDefault(currentUid)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(
                        transientMessage = "Set as your default location.",
                        activeLocation = it.activeLocation?.copy(isDefault = true),
                    )
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(destinationSheet = it.destinationSheet.copy(errorMessage = "Couldn't set as default. Try again."))
                }
            }
        }
    }

    private suspend fun applySelectedDestination(selection: LocationSelection) {
        applyLocationInternals(selection)
        _uiState.update {
            it.copy(
                activeLocation = selection.toActiveLocationUi(isDefault = false),
                isDestinationSheetOpen = false,
                destinationSheet = it.destinationSheet.copy(isFetchingDeviceLocation = false, showManualEntry = false, errorMessage = null),
            )
        }
        analyticsLogger.logEvent("explore_destination_changed")
        runFullSearch()
        loadTrendingNearby()
    }

    private companion object {
        const val TRENDING_LIMIT_PER_TYPE = 20
        const val TRENDING_DISPLAY_COUNT = 8
        const val DESTINATION_SEARCH_DEBOUNCE_MS = 400L
    }
}

private fun PrivateProfile.toLocationSelectionOrNull(): LocationSelection? {
    val geo = homeGeo ?: return null
    return LocationSelection(
        label = homeLocationLabel ?: homeCity ?: "Your default location",
        geo = geo,
        geohash = homeGeohash,
        city = homeCity,
        state = homeState,
        country = homeCountry,
        postalCode = null,
        timezone = timezone,
        source = LocationSource.MANUAL,
        accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
    )
}
