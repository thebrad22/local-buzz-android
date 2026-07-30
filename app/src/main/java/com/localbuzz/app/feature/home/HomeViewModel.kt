package com.localbuzz.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.datasource.eventdiscovery.LocationDiscoveryTrigger
import com.localbuzz.app.data.datasource.firestore.FirestorePaths
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.domain.time.HomeDateRanges
import com.localbuzz.app.feature.home.model.FeedItem
import com.localbuzz.app.feature.home.model.HomeCategoryChip
import com.localbuzz.app.feature.home.model.HomeOfflineState
import com.localbuzz.app.feature.home.model.SectionUiState
import com.localbuzz.app.feature.home.ranking.RankHomeContentUseCase
import com.localbuzz.app.feature.home.usecase.HomeFeedBundle
import com.localbuzz.app.feature.home.usecase.HomeLocationController
import com.localbuzz.app.feature.home.usecase.HomeLocationOutcome
import com.localbuzz.app.feature.home.usecase.LoadHomeFeedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/**
 * Home's coordinator ViewModel — combines the section use cases
 * ([LoadHomeFeedUseCase], [RankHomeContentUseCase], [HomeLocationController])
 * rather than owning ranking/time-range/query logic itself, per
 * `APP_SPEC.md`'s "avoid one massive HomeViewModel" guidance. Every
 * repository call funnels through one of those, never Firestore directly.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val savedItemRepository: SavedItemRepository,
    private val reportRepository: ReportRepository,
    private val entitlementRepository: EntitlementRepository,
    private val homeLocationStore: HomeLocationStore,
    private val homeLocationController: HomeLocationController,
    private val loadHomeFeedUseCase: LoadHomeFeedUseCase,
    private val rankHomeContentUseCase: RankHomeContentUseCase,
    private val analyticsLogger: AnalyticsLogger,
    private val locationDiscoveryTrigger: LocationDiscoveryTrigger,
    private val clock: Clock,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(HomeUiState(isSignedIn = uid != null))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** The ranked-but-not-yet-displayed remainder of each section — lets
     * [HomeUiAction.LoadMore] reveal more of an already-fetched batch
     * without a new network call (`HOME_FEED.md`'s pagination strategy). */
    private var feedCache: HomeFeedCache? = null
    private val displayLimits = mutableMapOf(
        HomeSection.RECOMMENDED to SECTION_INITIAL_LIMIT,
        HomeSection.TODAY to SECTION_INITIAL_LIMIT,
        HomeSection.WEEKEND to SECTION_INITIAL_LIMIT,
        HomeSection.SPECIALS to SECTION_INITIAL_LIMIT,
        HomeSection.NEW_BUSINESSES to SECTION_INITIAL_LIMIT,
    )

    private var effectiveLocation: LocationSelection? = null
    private var effectiveZone: ZoneId = ZoneId.systemDefault()
    private var cachedProfile: PrivateProfile? = null
    private var interests: List<String> = emptyList()
    private var profileRadiusMiles: Int = DEFAULT_RADIUS_MILES
    private var searchJob: Job? = null
    private var isRefreshInFlight = false

    init {
        observeSavedItems()
        viewModelScope.launch { initialize() }
    }

    fun onAction(action: HomeUiAction) {
        when (action) {
            HomeUiAction.Refresh -> refresh(userInitiated = true)
            is HomeUiAction.SelectCategory -> selectCategory(action.chip)

            HomeUiAction.OpenLocationSelector -> openLocationSelector()
            HomeUiAction.DismissLocationSelector -> _uiState.update { it.copy(isLocationSheetOpen = false) }
            HomeUiAction.UseCurrentLocation -> useCurrentLocation()
            is HomeUiAction.LocationPermissionResult -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(permissionState = action.state))
            }
            is HomeUiAction.SearchLocationQueryChanged -> onSearchQueryChanged(action.query)
            is HomeUiAction.SelectLocation -> selectLocation(action.selection)
            HomeUiAction.ShowManualLocationEntry -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(showManualEntry = true))
            }
            is HomeUiAction.ManualCityChanged -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(manualCity = action.value))
            }
            is HomeUiAction.ManualStateChanged -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(manualState = action.value))
            }
            is HomeUiAction.ManualCountryChanged -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(manualCountry = action.value))
            }
            is HomeUiAction.ManualPostalCodeChanged -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(manualPostalCode = action.value))
            }
            HomeUiAction.SubmitManualLocation -> submitManualLocation()
            HomeUiAction.ClearTemporaryLocation -> clearTemporaryLocation()
            HomeUiAction.SetDefaultLocation -> setDefaultLocation()
            HomeUiAction.OpenRadiusPicker -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(showRadiusPicker = true))
            }
            HomeUiAction.DismissRadiusPicker -> _uiState.update {
                it.copy(locationSheet = it.locationSheet.copy(showRadiusPicker = false))
            }
            is HomeUiAction.ChangeRadius -> changeRadius(action.radiusMiles)

            is HomeUiAction.OpenEvent ->
                analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "event"))
            is HomeUiAction.OpenSpecial ->
                analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "special"))
            is HomeUiAction.OpenBusiness ->
                analyticsLogger.logEvent("content_card_opened", mapOf("content_type" to "business"))
            HomeUiAction.OpenNotifications -> analyticsLogger.logEvent("home_viewed", mapOf("surface" to "notifications"))

            is HomeUiAction.SaveItem -> saveItem(action.entityType, action.entityId)
            is HomeUiAction.UnsaveItem -> unsaveItem(action.entityType, action.entityId)
            is HomeUiAction.ShareItem ->
                analyticsLogger.logEvent("content_shared", mapOf("content_type" to action.entityType.value))
            is HomeUiAction.OpenDirections ->
                analyticsLogger.logEvent("directions_opened", mapOf("content_type" to action.entityType.value))

            is HomeUiAction.OpenReportSheet -> _uiState.update {
                it.copy(reportSheet = ReportSheetUiState(entityType = action.entityType, entityId = action.entityId))
            }
            HomeUiAction.DismissReportSheet -> _uiState.update { it.copy(reportSheet = null) }
            is HomeUiAction.ReportReasonSelected -> _uiState.update {
                it.copy(reportSheet = it.reportSheet?.copy(selectedReason = action.reason, errorMessage = null))
            }
            is HomeUiAction.ReportDetailsChanged -> _uiState.update {
                it.copy(reportSheet = it.reportSheet?.copy(details = action.value))
            }
            HomeUiAction.SubmitReport -> submitReport()

            is HomeUiAction.LoadMore -> loadMore(action.section)
            is HomeUiAction.RetrySection -> retrySection(action.section)

            HomeUiAction.ErrorMessageShown -> _uiState.update { it.copy(errorMessage = null) }
            HomeUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    // ---- Initial load / refresh ----

    private suspend fun initialize() {
        val currentUid = uid
        val profile = if (currentUid != null) {
            when (val result = userRepository.getPrivateProfile(currentUid)) {
                is DomainResult.Success -> result.value
                is DomainResult.Failure -> null
            }
        } else {
            null
        }
        cachedProfile = profile
        interests = profile?.interests.orEmpty()
        profileRadiusMiles = profile?.searchRadiusMiles ?: DEFAULT_RADIUS_MILES

        val storedChipId = homeLocationStore.loadSelectedCategoryChipId()
        val storedRadius = homeLocationStore.loadActiveRadiusMiles()
        val storedLocation = homeLocationStore.loadActiveLocation()
        val storedLastRefreshMillis = homeLocationStore.loadLastSuccessfulRefreshEpochMillis()

        val resolvedLocation = storedLocation ?: profile?.toLocationSelectionOrNull()
        val isDefault = storedLocation == null && resolvedLocation != null
        applyLocationInternals(resolvedLocation)

        val radius = (storedRadius ?: profileRadiusMiles)
            .coerceIn(HomeLocationController.MIN_RADIUS_MILES, HomeLocationController.MAX_RADIUS_MILES)
        val chip = HomeCategoryChip.fromId(storedChipId)

        _uiState.update {
            it.copy(
                activeLocation = resolvedLocation?.toActiveLocationUi(isDefault),
                activeRadiusMiles = radius,
                selectedCategory = chip,
                lastSuccessfulRefresh = storedLastRefreshMillis?.let(Instant::ofEpochMilli),
            )
        }

        refresh(userInitiated = false)
    }

    private fun refresh(userInitiated: Boolean) {
        if (isRefreshInFlight) return
        isRefreshInFlight = true
        viewModelScope.launch {
            val geo = effectiveLocation?.geo
            if (geo == null) {
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        isRefreshing = false,
                        recommended = SectionUiState.Empty,
                        today = SectionUiState.Empty,
                        weekend = SectionUiState.Empty,
                        specials = SectionUiState.Empty,
                        newBusinesses = SectionUiState.Empty,
                    )
                }
                isRefreshInFlight = false
                return@launch
            }

            _uiState.update { current ->
                current.copy(
                    isRefreshing = true,
                    offlineState = if (current.offlineState == HomeOfflineState.OFFLINE_CACHED ||
                        current.offlineState == HomeOfflineState.OFFLINE_NO_CACHE
                    ) {
                        current.offlineState
                    } else {
                        HomeOfflineState.ONLINE_REFRESHING
                    },
                )
            }
            displayLimits.keys.forEach { displayLimits[it] = SECTION_INITIAL_LIMIT }

            val isProActive = entitlementRepository.entitlementStatus.first().isProActive
            val bundle = loadHomeFeedUseCase(
                center = geo,
                radiusMiles = uiState.value.activeRadiusMiles.toDouble(),
                categoryChip = uiState.value.selectedCategory,
                limit = MAX_FETCHED_PER_SECTION,
            )
            applyBundle(bundle, isProActive)

            if (userInitiated) analyticsLogger.logEvent("home_refreshed")
            isRefreshInFlight = false
        }
    }

    private suspend fun applyBundle(bundle: HomeFeedBundle, isProActive: Boolean) {
        val hadDataBefore = feedCache != null
        val now = clock.instant()
        val chip = uiState.value.selectedCategory
        val radius = uiState.value.activeRadiusMiles.toDouble()
        val interestSet = interests.toSet()

        val eventsSuccess = bundle.events as? DomainResult.Success<NearbyQueryPage<Event>>
        val specialsSuccess = bundle.specials as? DomainResult.Success<NearbyQueryPage<Special>>
        val businessesSuccess = bundle.businesses as? DomainResult.Success<NearbyQueryPage<Business>>

        val eventMatches = eventsSuccess?.value?.matches.orEmpty()
        val specialMatches = specialsSuccess?.value?.matches.orEmpty()
        val businessMatches = businessesSuccess?.value?.matches.orEmpty()

        // Best-effort business name/verification join for specials --
        // Special has no embedded business name (see FeedItem.SpecialItem's
        // doc comment); only covers businesses that also matched this same
        // refresh's nearby-businesses query.
        val businessSummaryById = businessMatches.associate {
            it.item.id to (it.item.name to (it.item.verificationStatus == com.localbuzz.app.domain.model.BusinessVerificationStatus.VERIFIED))
        }

        // Nearby Specials: published isn't enough on its own -- also must be
        // within its validity window (Firestore can't combine that range
        // filter with the geohash range server-side; see HOME_FEED.md).
        val activeSpecialMatches = specialMatches.filter { it.item.startsAt <= now && it.item.expiresAt > now }

        // "New on LocalBuzz" -- created within the last 60 days.
        val newBusinessMatches = businessMatches.filter { match ->
            val createdAt = match.item.createdAt
            createdAt != null && Duration.between(createdAt, now).toDays() <= NEW_BUSINESS_WINDOW_DAYS
        }

        val next5DaysRange = HomeDateRanges.next5DaysRange(clock, effectiveZone)
        val weekendRange = HomeDateRanges.weekendRange(clock, effectiveZone)
        android.util.Log.d("HB_DEBUG", "now=$now zone=$effectiveZone next5Start=${next5DaysRange.start} next5End=${next5DaysRange.endInclusive} totalEventMatches=${eventMatches.size}")
        eventMatches.forEach { m ->
            android.util.Log.d("HB_DEBUG", "event id=${m.item.id} title=${m.item.title} startAt=${m.item.startAt} endAt=${m.item.endAt} tz=${m.item.timezone} status=${m.item.status}")
        }
        val todayEventMatches = eventMatches.filter { match ->
            val zone = HomeDateRanges.zoneForEvent(match.item.timezone, effectiveZone)
            HomeDateRanges.overlaps(match.item.startAt, match.item.endAt, zone, next5DaysRange.start, next5DaysRange.endInclusive)
        }
        val weekendEventMatches = eventMatches.filter { match ->
            val zone = HomeDateRanges.zoneForEvent(match.item.timezone, effectiveZone)
            HomeDateRanges.overlaps(match.item.startAt, match.item.endAt, zone, weekendRange.start, weekendRange.endInclusive)
        }

        val recommendedCandidates = buildList {
            if (chip.includeEventsInRecommended) {
                eventMatches.forEach { add(FeedItem.EventItem(it.item, it.distanceMiles, it.item.sponsored)) }
            }
            if (chip.includeSpecialsInRecommended) {
                activeSpecialMatches.forEach {
                    val summary = businessSummaryById[it.item.businessId]
                    add(FeedItem.SpecialItem(it.item, it.distanceMiles, it.item.sponsored, summary?.first, summary?.second ?: false))
                }
            }
            if (chip.includeBusinessesInRecommended) {
                businessMatches.forEach { add(FeedItem.BusinessItem(it.item, it.distanceMiles)) }
            }
        }

        val rankedRecommended = rankHomeContentUseCase(
            recommendedCandidates, radius, now, interestSet, isProActive, MAX_FETCHED_PER_SECTION,
        )
        val rankedToday = rankHomeContentUseCase(
            todayEventMatches.map { FeedItem.EventItem(it.item, it.distanceMiles, it.item.sponsored) },
            radius, now, interestSet, isProActive, MAX_FETCHED_PER_SECTION,
        ).filterIsInstance<FeedItem.EventItem>()
        val rankedWeekend = rankHomeContentUseCase(
            weekendEventMatches.map { FeedItem.EventItem(it.item, it.distanceMiles, it.item.sponsored) },
            radius, now, interestSet, isProActive, MAX_FETCHED_PER_SECTION,
        ).filterIsInstance<FeedItem.EventItem>()
        val rankedSpecials = rankHomeContentUseCase(
            activeSpecialMatches.map {
                val summary = businessSummaryById[it.item.businessId]
                FeedItem.SpecialItem(it.item, it.distanceMiles, it.item.sponsored, summary?.first, summary?.second ?: false)
            },
            radius, now, interestSet, isProActive, MAX_FETCHED_PER_SECTION,
        ).filterIsInstance<FeedItem.SpecialItem>()
        val rankedNewBusinesses = rankHomeContentUseCase(
            newBusinessMatches.map { FeedItem.BusinessItem(it.item, it.distanceMiles) },
            radius, now, interestSet, isProActive, MAX_FETCHED_PER_SECTION,
        ).filterIsInstance<FeedItem.BusinessItem>()

        feedCache = HomeFeedCache(rankedRecommended, rankedToday, rankedWeekend, rankedSpecials, rankedNewBusinesses)

        val anySuccess = eventsSuccess != null || specialsSuccess != null || businessesSuccess != null
        val anyFromCache = listOfNotNull(
            eventsSuccess?.value?.isFromCache,
            specialsSuccess?.value?.isFromCache,
            businessesSuccess?.value?.isFromCache,
        ).any { it }
        val firstFailure = (bundle.events as? DomainResult.Failure)
            ?: (bundle.specials as? DomainResult.Failure)
            ?: (bundle.businesses as? DomainResult.Failure)

        val previous = uiState.value
        val newRecommended = singleSourceSectionState(
            anySuccess, firstFailure, hidden = false, rankedRecommended, previous.recommended,
            displayLimits.getValue(HomeSection.RECOMMENDED),
        )
        val newToday = singleSourceSectionState(
            eventsSuccess != null, bundle.events as? DomainResult.Failure, chip.hidesTodayWeekendSections,
            rankedToday, previous.today, displayLimits.getValue(HomeSection.TODAY),
        )
        val newWeekend = singleSourceSectionState(
            eventsSuccess != null, bundle.events as? DomainResult.Failure, chip.hidesTodayWeekendSections,
            rankedWeekend, previous.weekend, displayLimits.getValue(HomeSection.WEEKEND),
        )
        val newSpecials = singleSourceSectionState(
            specialsSuccess != null, bundle.specials as? DomainResult.Failure, chip.hidesSpecialsSection,
            rankedSpecials, previous.specials, displayLimits.getValue(HomeSection.SPECIALS),
        )
        val newNewBusinesses = singleSourceSectionState(
            businessesSuccess != null, bundle.businesses as? DomainResult.Failure, chip.hidesNewBusinessesSection,
            rankedNewBusinesses, previous.newBusinesses, displayLimits.getValue(HomeSection.NEW_BUSINESSES),
        )

        val offlineState = when {
            !anySuccess && hadDataBefore -> HomeOfflineState.OFFLINE_CACHED
            !anySuccess && !hadDataBefore -> HomeOfflineState.OFFLINE_NO_CACHE
            anyFromCache -> HomeOfflineState.OFFLINE_CACHED
            else -> {
                val lastRefresh = if (anySuccess) now else previous.lastSuccessfulRefresh
                if (lastRefresh != null && Duration.between(lastRefresh, now) > STALE_THRESHOLD) {
                    HomeOfflineState.STALE
                } else {
                    HomeOfflineState.ONLINE_FRESH
                }
            }
        }

        _uiState.update {
            it.copy(
                isInitialLoading = false,
                isRefreshing = false,
                recommended = newRecommended,
                today = newToday,
                weekend = newWeekend,
                specials = newSpecials,
                newBusinesses = newNewBusinesses,
                offlineState = offlineState,
                lastSuccessfulRefresh = if (anySuccess) now else previous.lastSuccessfulRefresh,
                errorMessage = if (!anySuccess && !hadDataBefore) {
                    firstFailure?.error?.toHomeErrorMessage() ?: "Couldn't load your feed. Check your connection and try again."
                } else {
                    null
                },
            )
        }

        if (anySuccess) {
            homeLocationStore.saveLastSuccessfulRefreshEpochMillis(now.toEpochMilli())
        }
    }

    private fun <T> singleSourceSectionState(
        succeeded: Boolean,
        failure: DomainResult.Failure?,
        hidden: Boolean,
        rankedItems: List<T>,
        previous: SectionUiState<T>,
        displayLimit: Int,
    ): SectionUiState<T> {
        if (hidden) return SectionUiState.Empty
        if (succeeded) return SectionUiState.fromItems(rankedItems.take(displayLimit), rankedItems.size > displayLimit)
        val hasPreviousContent = previous is SectionUiState.Content && previous.items.isNotEmpty()
        return if (hasPreviousContent) previous else SectionUiState.Error(failure?.error ?: DomainError.Unknown())
    }

    private fun loadMore(section: HomeSection) {
        val cache = feedCache ?: return
        val newLimit = (displayLimits.getValue(section) + SECTION_PAGE_SIZE).also { displayLimits[section] = it }
        _uiState.update { state ->
            when (section) {
                HomeSection.RECOMMENDED -> state.copy(
                    recommended = SectionUiState.fromItems(cache.recommended.take(newLimit), cache.recommended.size > newLimit),
                )
                HomeSection.TODAY -> state.copy(
                    today = SectionUiState.fromItems(cache.today.take(newLimit), cache.today.size > newLimit),
                )
                HomeSection.WEEKEND -> state.copy(
                    weekend = SectionUiState.fromItems(cache.weekend.take(newLimit), cache.weekend.size > newLimit),
                )
                HomeSection.SPECIALS -> state.copy(
                    specials = SectionUiState.fromItems(cache.specials.take(newLimit), cache.specials.size > newLimit),
                )
                HomeSection.NEW_BUSINESSES -> state.copy(
                    newBusinesses = SectionUiState.fromItems(cache.newBusinesses.take(newLimit), cache.newBusinesses.size > newLimit),
                )
            }
        }
    }

    /** All three collections are fetched together in one [HomeFeedBundle]
     * call, so there is no independent per-collection retry path yet — this
     * re-runs the same full refresh (`HOME_FEED.md`'s documented
     * simplification for this chunk). */
    @Suppress("UNUSED_PARAMETER")
    private fun retrySection(section: HomeSection) {
        refresh(userInitiated = false)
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
                is DomainResult.Success -> analyticsLogger.logEvent("content_saved", mapOf("content_type" to entityType.value))
                is DomainResult.Failure -> _uiState.update {
                    it.copy(savedItemIds = it.savedItemIds - itemId, transientMessage = "Couldn't save — try again.")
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
                _uiState.update { it.copy(savedItemIds = it.savedItemIds + itemId, transientMessage = "Couldn't remove — try again.") }
            }
        }
    }

    // ---- Reporting ----

    private fun submitReport() {
        val sheet = uiState.value.reportSheet ?: return
        if (sheet.isSubmitting || sheet.didSubmit) return
        val reason = sheet.selectedReason
        if (reason == null) {
            _uiState.update { it.copy(reportSheet = sheet.copy(errorMessage = "Choose a reason.")) }
            return
        }
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(reportSheet = sheet.copy(errorMessage = "Sign in to submit a report.")) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(reportSheet = it.reportSheet?.copy(isSubmitting = true, errorMessage = null)) }
            val result = reportRepository.createReport(
                currentUid, sheet.entityType, sheet.entityId, reason, sheet.details.trim().ifBlank { null },
            )
            _uiState.update { current ->
                val latestSheet = current.reportSheet ?: return@update current
                when (result) {
                    is DomainResult.Success -> current.copy(reportSheet = latestSheet.copy(isSubmitting = false, didSubmit = true))
                    is DomainResult.Failure -> current.copy(
                        reportSheet = latestSheet.copy(isSubmitting = false, errorMessage = "Couldn't submit your report. Try again."),
                    )
                }
            }
        }
    }

    // ---- Location selector ----

    private fun openLocationSelector() {
        viewModelScope.launch {
            val recents = homeLocationController.recentLocations()
            _uiState.update {
                it.copy(
                    isLocationSheetOpen = true,
                    locationSheet = it.locationSheet.copy(
                        recentLocations = recents,
                        radiusMiles = it.activeRadiusMiles,
                        isCurrentLocationDefault = it.activeLocation?.isDefault ?: false,
                        errorMessage = null,
                    ),
                )
            }
        }
    }

    private fun useCurrentLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(locationSheet = it.locationSheet.copy(isFetchingDeviceLocation = true, errorMessage = null)) }
            when (val outcome = homeLocationController.useCurrentLocation()) {
                is HomeLocationOutcome.Selected -> applySelectedLocation(outcome.selection)
                HomeLocationOutcome.PermissionDenied ->
                    setLocationSheetError("Location permission is needed to use your current location.")
                HomeLocationOutcome.PermissionDeniedPermanently -> setLocationSheetError(
                    "Location access is turned off for LocalBuzz. Enable it in Settings, or search for your city instead.",
                )
                HomeLocationOutcome.ServicesDisabled ->
                    setLocationSheetError("Turn on location services, or search for your city instead.")
                HomeLocationOutcome.Unavailable ->
                    setLocationSheetError("Couldn't determine your location. Try searching for your city instead.")
                HomeLocationOutcome.Timeout ->
                    setLocationSheetError("That took too long. Try again or search for your city.")
            }
        }
    }

    private fun setLocationSheetError(message: String) {
        _uiState.update { it.copy(locationSheet = it.locationSheet.copy(isFetchingDeviceLocation = false, errorMessage = message)) }
    }

    private fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(locationSheet = it.locationSheet.copy(searchQuery = query)) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(locationSheet = it.locationSheet.copy(searchResults = emptyList(), isSearching = false)) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _uiState.update { it.copy(locationSheet = it.locationSheet.copy(isSearching = true)) }
            when (val result = homeLocationController.search(query)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(locationSheet = it.locationSheet.copy(isSearching = false, searchResults = result.value))
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(locationSheet = it.locationSheet.copy(isSearching = false, errorMessage = result.error.toHomeErrorMessage()))
                }
            }
        }
    }

    private fun selectLocation(selection: LocationSelection) {
        viewModelScope.launch {
            homeLocationController.selectLocation(selection)
            applySelectedLocation(selection)
        }
    }

    private fun submitManualLocation() {
        val sheet = uiState.value.locationSheet
        if (sheet.manualCity.isBlank() || sheet.manualCountry.isBlank()) {
            _uiState.update { it.copy(locationSheet = it.locationSheet.copy(errorMessage = "Enter at least a city and country.")) }
            return
        }
        viewModelScope.launch {
            val selection = homeLocationController.resolveManual(
                sheet.manualCity.trim(),
                sheet.manualState.trim().ifBlank { null },
                sheet.manualCountry.trim(),
                sheet.manualPostalCode.trim().ifBlank { null },
            )
            applySelectedLocation(selection)
        }
    }

    private fun clearTemporaryLocation() {
        viewModelScope.launch {
            homeLocationController.clearTemporaryLocation()
            val fallback = cachedProfile?.toLocationSelectionOrNull()
            if (fallback != null) {
                applyLocationInternals(fallback)
                _uiState.update {
                    it.copy(activeLocation = fallback.toActiveLocationUi(isDefault = true), isLocationSheetOpen = false)
                }
            } else {
                applyLocationInternals(null)
                _uiState.update { it.copy(activeLocation = null, isLocationSheetOpen = false) }
            }
            refresh(userInitiated = false)
        }
    }

    private fun setDefaultLocation() {
        val currentUid = uid ?: return
        val location = effectiveLocation ?: return
        viewModelScope.launch {
            when (val result = homeLocationController.setAsDefault(currentUid, location, uiState.value.activeRadiusMiles)) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(
                        transientMessage = "Set as your default location.",
                        activeLocation = it.activeLocation?.copy(isDefault = true),
                        locationSheet = it.locationSheet.copy(isCurrentLocationDefault = true),
                    )
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(locationSheet = it.locationSheet.copy(errorMessage = result.error.toHomeErrorMessage()))
                }
            }
        }
    }

    private suspend fun applySelectedLocation(selection: LocationSelection) {
        applyLocationInternals(selection)
        _uiState.update {
            it.copy(
                activeLocation = selection.toActiveLocationUi(isDefault = false),
                isLocationSheetOpen = false,
                locationSheet = it.locationSheet.copy(isFetchingDeviceLocation = false, showManualEntry = false, errorMessage = null),
            )
        }
        analyticsLogger.logEvent("home_location_changed")
        refresh(userInitiated = false)
    }

    private fun applyLocationInternals(selection: LocationSelection?) {
        effectiveLocation = selection
        effectiveZone = selection?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        _uiState.update { it.copy(activeTimezoneId = effectiveZone.id) }
        triggerWeeklyDiscoveryIfNeeded(selection)
    }

    /** Fire-and-forget -- see [LocationDiscoveryTrigger]'s doc comment. Never awaited, never lets a slow/failed Gemini call delay or fail the location-open flow that reaches here. */
    private fun triggerWeeklyDiscoveryIfNeeded(selection: LocationSelection?) {
        val geo = selection?.geo ?: return
        viewModelScope.launch { locationDiscoveryTrigger.maybeTriggerWeeklyDiscovery(selection.label, geo) }
    }

    private fun changeRadius(radiusMiles: Int) {
        val clamped = radiusMiles.coerceIn(HomeLocationController.MIN_RADIUS_MILES, HomeLocationController.MAX_RADIUS_MILES)
        viewModelScope.launch {
            homeLocationController.changeRadius(clamped)
            _uiState.update {
                it.copy(
                    activeRadiusMiles = clamped,
                    locationSheet = it.locationSheet.copy(radiusMiles = clamped, showRadiusPicker = false),
                )
            }
            analyticsLogger.logEvent("home_radius_changed")
            refresh(userInitiated = false)
        }
    }

    private fun selectCategory(chip: HomeCategoryChip) {
        if (chip == uiState.value.selectedCategory) return
        viewModelScope.launch {
            homeLocationStore.saveSelectedCategoryChipId(chip.id)
            _uiState.update { it.copy(selectedCategory = chip) }
            analyticsLogger.logEvent("home_category_selected", mapOf("category" to chip.id))
            refresh(userInitiated = false)
        }
    }

    private data class HomeFeedCache(
        val recommended: List<FeedItem>,
        val today: List<FeedItem.EventItem>,
        val weekend: List<FeedItem.EventItem>,
        val specials: List<FeedItem.SpecialItem>,
        val newBusinesses: List<FeedItem.BusinessItem>,
    )

    private companion object {
        const val DEFAULT_RADIUS_MILES = 25
        const val SECTION_INITIAL_LIMIT = 10
        const val SECTION_PAGE_SIZE = 10
        const val MAX_FETCHED_PER_SECTION = 60
        const val NEW_BUSINESS_WINDOW_DAYS = 60L
        const val SEARCH_DEBOUNCE_MS = 400L
        val STALE_THRESHOLD: Duration = Duration.ofHours(6)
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

private fun LocationSelection.toActiveLocationUi(isDefault: Boolean) =
    ActiveLocationUi(label = label, source = source, accuracyCategory = accuracyCategory, isDefault = isDefault)
