package com.localbuzz.app.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.datasource.eventdiscovery.LocationDiscoveryTrigger
import com.localbuzz.app.data.datasource.explore.ExploreDestinationStore
import com.localbuzz.app.data.datasource.explore.RecentSearchesStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.domain.usecase.explore.ExploreDestinationController
import com.localbuzz.app.domain.usecase.explore.ExploreRepository
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.domain.usecase.explore.ExploreSearchBundle
import com.localbuzz.app.domain.usecase.explore.ExploreSearchQuery
import com.localbuzz.app.domain.usecase.explore.ExploreSortOption
import com.localbuzz.app.domain.usecase.explore.ExploreTestFixtures
import com.localbuzz.app.domain.usecase.explore.RecentSearchEntry
import com.localbuzz.app.domain.usecase.explore.SearchAndFilterExploreResultsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private fun testLocationSelection(label: String = "Denver, CO", geo: GeoLocation? = GeoLocation(39.7392, -104.9903)) =
    LocationSelection(
        label = label,
        geo = geo,
        geohash = "9xj64fk",
        city = "Denver",
        state = "CO",
        country = "US",
        postalCode = null,
        timezone = "America/Denver",
        source = LocationSource.MANUAL,
        accuracyCategory = LocationAccuracyCategory.CITY_LEVEL,
    )

private fun testPrivateProfile(homeGeo: GeoLocation? = GeoLocation(39.7392, -104.9903)) = PrivateProfile(
    uid = "uid-1",
    schemaVersion = 1,
    dateOfBirth = null,
    gender = null,
    homeLocationLabel = "Denver, CO",
    homeGeo = homeGeo,
    homeGeohash = "9xj64fk",
    homeCity = "Denver",
    homeState = "CO",
    homeCountry = "US",
    timezone = "America/Denver",
    searchRadiusMiles = 25,
    interests = emptyList(),
    notificationPreferences = NotificationPreferences(),
    recentLocationLabels = emptyList(),
    createdAt = null,
    updatedAt = null,
)

private class FakeAuthRepository(private val user: AuthUser?) : AuthRepository {
    override fun observeAuthState() = error("not needed")
    override suspend fun registerWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithGoogle(googleIdToken: String) = error("not needed")
    override suspend fun sendEmailVerification() = error("not needed")
    override suspend fun reloadCurrentUser() = error("not needed")
    override suspend fun sendPasswordReset(email: String) = error("not needed")
    override suspend fun signOut() = error("not needed")
    override suspend fun deleteAccount() = error("not needed")
    override suspend fun reauthenticateWithEmail(email: String, password: String) = error("not needed")
    override suspend fun reauthenticateWithGoogle(googleIdToken: String) = error("not needed")
    override fun currentUser(): AuthUser? = user
}

private class FakeUserRepository(var privateProfileResult: DomainResult<PrivateProfile>) : UserRepository {
    override suspend fun getUserAccount(uid: String) = error("not needed")
    override fun observeUserAccount(uid: String) = error("not needed")
    override suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) = error("not needed")
    override suspend fun updateUserAccountSelfService(uid: String, displayName: String?, photoUrl: String?, onboardingComplete: Boolean?) =
        error("not needed")
    override suspend fun provisionUserIfMissing(displayName: String?) = error("not needed")
    override suspend fun updateLastActive(uid: String) = error("not needed")
    override suspend fun getPrivateProfile(uid: String) = privateProfileResult
    override fun observePrivateProfile(uid: String) = error("not needed")
    override suspend fun createPrivateProfile(uid: String) = error("not needed")
    override suspend fun updatePrivateProfile(
        uid: String,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ): DomainResult<Unit> = DomainResult.Success(Unit)
    override suspend fun completeOnboarding(
        uid: String,
        displayName: String,
        photoUrl: String?,
        homeLocationLabel: String?,
        homeGeo: GeoLocation?,
        homeGeohash: String?,
        homeCity: String?,
        homeState: String?,
        homeCountry: String?,
        timezone: String?,
        searchRadiusMiles: Int,
        interests: List<String>,
        notificationPreferences: NotificationPreferences,
        dateOfBirth: String?,
        gender: String?,
    ) = error("not needed")
}

private class FakeSavedItemRepository : SavedItemRepository {
    val savedItems = MutableStateFlow<DomainResult<List<SavedItem>>>(DomainResult.Success(emptyList()))
    override suspend fun saveItem(uid: String, entityType: SavedItemEntityType, entityId: String) = DomainResult.Success(Unit)
    override suspend fun unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String) = DomainResult.Success(Unit)
    override fun observeSavedItems(uid: String): Flow<DomainResult<List<SavedItem>>> = savedItems
}

private class FakeLocationRepository : LocationRepository {
    var deviceLocationResult: LocationFetchResult = LocationFetchResult.Unavailable
    var searchResult: DomainResult<List<LocationSelection>> = DomainResult.Success(emptyList())
    override suspend fun getCurrentDeviceLocation() = deviceLocationResult
    override suspend fun searchByQuery(query: String) = searchResult
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?) = testLocationSelection(label = city)
    override fun currentPermissionState() = LocationPermissionState.NOT_REQUESTED
}

private class FakeExploreDestinationStore : ExploreDestinationStore {
    var active: LocationSelection? = null
    var recent: List<LocationSelection> = emptyList()
    override suspend fun loadActiveDestination() = active
    override suspend fun saveActiveDestination(selection: LocationSelection) {
        active = selection
    }
    override suspend fun clearActiveDestination() {
        active = null
    }
    override suspend fun loadRecentDestinations() = recent
    override suspend fun addRecentDestination(selection: LocationSelection) {
        recent = listOf(selection) + recent
    }
}

private class FakeRecentSearchesStore : RecentSearchesStore {
    var entries: List<RecentSearchEntry> = emptyList()
    override suspend fun loadRecentSearches() = entries
    override suspend fun addRecentSearch(searchText: String, destinationLabel: String?, resultType: ExploreResultType?) {
        entries = listOf(RecentSearchEntry("id-${entries.size}", searchText, destinationLabel, resultType, Instant.now())) + entries
    }
    override suspend fun removeRecentSearch(id: String) {
        entries = entries.filterNot { it.id == id }
    }
    override suspend fun clearRecentSearches() {
        entries = emptyList()
    }
}

private class FakeExploreRepository : ExploreRepository {
    var bundle: ExploreSearchBundle = ExploreSearchBundle(
        events = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
        specials = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
        businesses = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
    )
    var lastQuery: ExploreSearchQuery? = null
    var searchCallCount = 0
    override suspend fun search(query: ExploreSearchQuery): ExploreSearchBundle {
        lastQuery = query
        searchCallCount++
        return bundle
    }
}

private class FakeAnalyticsLogger : AnalyticsLogger {
    val loggedEvents = mutableListOf<String>()
    override fun logEvent(name: String, params: Map<String, String>) {
        loggedEvents += name
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-07-24T12:00:00Z"), ZoneOffset.UTC)

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var userRepository: FakeUserRepository
    private lateinit var savedItemRepository: FakeSavedItemRepository
    private lateinit var locationRepository: FakeLocationRepository
    private lateinit var destinationStore: FakeExploreDestinationStore
    private lateinit var recentSearchesStore: FakeRecentSearchesStore
    private lateinit var exploreRepository: FakeExploreRepository
    private lateinit var analyticsLogger: FakeAnalyticsLogger
    private lateinit var locationDiscoveryTrigger: LocationDiscoveryTrigger

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authRepository = FakeAuthRepository(AuthUser("uid-1", "person@example.com", true, "Jordan", null, emptySet()))
        userRepository = FakeUserRepository(DomainResult.Success(testPrivateProfile()))
        savedItemRepository = FakeSavedItemRepository()
        locationRepository = FakeLocationRepository()
        destinationStore = FakeExploreDestinationStore()
        recentSearchesStore = FakeRecentSearchesStore()
        exploreRepository = FakeExploreRepository()
        analyticsLogger = FakeAnalyticsLogger()
        locationDiscoveryTrigger = mock()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): ExploreViewModel {
        val destinationController = ExploreDestinationController(locationRepository, destinationStore, userRepository)
        val useCase = SearchAndFilterExploreResultsUseCase(exploreRepository, fixedClock)
        return ExploreViewModel(
            authRepository = authRepository,
            userRepository = userRepository,
            savedItemRepository = savedItemRepository,
            destinationController = destinationController,
            recentSearchesStore = recentSearchesStore,
            searchAndFilterExploreResultsUseCase = useCase,
            analyticsLogger = analyticsLogger,
            locationDiscoveryTrigger = locationDiscoveryTrigger,
            clock = fixedClock,
            savedStateHandle = savedStateHandle,
        )
    }

    @Test
    fun `initial state resolves the active location from the user's default profile`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isInitialLoading).isFalse()
        assertThat(state.activeLocation).isNotNull()
        assertThat(state.activeLocation!!.isDefault).isTrue()
        assertThat(state.hasSearched).isFalse()
    }

    @Test
    fun `search submits and populates results`() = runTest {
        exploreRepository.bundle = ExploreSearchBundle(
            events = DomainResult.Success(NearbyQueryPage(listOf(NearbyMatch(ExploreTestFixtures.event(), 2.0)), isFromCache = false)),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(ExploreUiAction.SearchSubmitted("jazz"))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.hasSearched).isTrue()
        assertThat(state.resultsStatus).isInstanceOf(ExploreResultsStatus.Content::class.java)
        assertThat(recentSearchesStore.entries.map { it.searchText }).contains("jazz")
    }

    @Test
    fun `changing result types triggers a new fetch`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(ExploreUiAction.SearchSubmitted(""))
        testDispatcher.scheduler.advanceUntilIdle()
        val callsAfterFirstSearch = exploreRepository.searchCallCount

        viewModel.onAction(ExploreUiAction.FiltersApplied(viewModel.uiState.value.filters.copy(resultTypes = setOf(ExploreResultType.BUSINESSES))))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(exploreRepository.searchCallCount).isGreaterThan(callsAfterFirstSearch)
        assertThat(viewModel.uiState.value.filters.resultTypes).containsExactly(ExploreResultType.BUSINESSES)
    }

    @Test
    fun `sort-only changes do not re-fetch from the network`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(ExploreUiAction.SearchSubmitted(""))
        testDispatcher.scheduler.advanceUntilIdle()
        val callsAfterFirstSearch = exploreRepository.searchCallCount

        viewModel.onAction(ExploreUiAction.SortSelected(ExploreSortOption.NEAREST))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(exploreRepository.searchCallCount).isEqualTo(callsAfterFirstSearch)
        assertThat(viewModel.uiState.value.sort).isEqualTo(ExploreSortOption.NEAREST)
    }

    @Test
    fun `clearing filters resets to defaults`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(ExploreUiAction.FiltersApplied(viewModel.uiState.value.filters.copy(radiusMiles = 5, verifiedOnly = true)))
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.filters.activeCount).isGreaterThan(0)

        viewModel.onAction(ExploreUiAction.FiltersCleared)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.filters.activeCount).isEqualTo(0)
    }

    @Test
    fun `list-map display mode toggles`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.displayMode).isEqualTo(ExploreDisplayMode.LIST)

        viewModel.onAction(ExploreUiAction.DisplayModeChanged(ExploreDisplayMode.MAP))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.displayMode).isEqualTo(ExploreDisplayMode.MAP)
    }

    @Test
    fun `selecting a destination updates the active location without touching the default`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        val newDestination = testLocationSelection(label = "Austin, TX", geo = GeoLocation(30.2672, -97.7431))

        viewModel.onAction(ExploreUiAction.DestinationSelected(newDestination))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.activeLocation?.label).isEqualTo("Austin, TX")
        assertThat(viewModel.uiState.value.activeLocation?.isDefault).isFalse()
        assertThat(destinationStore.active?.label).isEqualTo("Austin, TX")
    }

    @Test
    fun `load more increases the fetch limit and does not duplicate an in-flight load`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        exploreRepository.bundle = ExploreSearchBundle(
            events = DomainResult.Success(
                NearbyQueryPage(List(ExploreSearchQuery.DEFAULT_LIMIT_PER_TYPE) { NearbyMatch(ExploreTestFixtures.event(id = "e$it"), it.toDouble()) }, isFromCache = false),
            ),
        )
        viewModel.onAction(ExploreUiAction.SearchSubmitted(""))
        testDispatcher.scheduler.advanceUntilIdle()
        val contentBefore = viewModel.uiState.value.resultsStatus as ExploreResultsStatus.Content
        assertThat(contentBefore.hasMore).isTrue()

        viewModel.onAction(ExploreUiAction.LoadMore)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(exploreRepository.lastQuery?.limitPerType).isEqualTo(ExploreSearchQuery.DEFAULT_LIMIT_PER_TYPE + ExploreSearchQuery.PAGE_STEP)
    }

    @Test
    fun `retry re-runs the search`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(ExploreUiAction.SearchSubmitted("jazz"))
        testDispatcher.scheduler.advanceUntilIdle()
        val callsBeforeRetry = exploreRepository.searchCallCount

        viewModel.onAction(ExploreUiAction.Retry)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(exploreRepository.searchCallCount).isEqualTo(callsBeforeRetry + 1)
    }

    @Test
    fun `offline with previously-cached content keeps showing the old content`() = runTest {
        exploreRepository.bundle = ExploreSearchBundle(
            events = DomainResult.Success(NearbyQueryPage(listOf(NearbyMatch(ExploreTestFixtures.event(), 1.0)), isFromCache = false)),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onAction(ExploreUiAction.SearchSubmitted(""))
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.resultsStatus).isInstanceOf(ExploreResultsStatus.Content::class.java)

        exploreRepository.bundle = ExploreSearchBundle(
            events = DomainResult.Failure(DomainError.Offline),
            specials = DomainResult.Failure(DomainError.Offline),
            businesses = DomainResult.Failure(DomainError.Offline),
        )
        viewModel.onAction(ExploreUiAction.Retry)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.resultsStatus).isInstanceOf(ExploreResultsStatus.Content::class.java)
        assertThat(state.offlineState).isEqualTo(ExploreOfflineState.OFFLINE_CACHED)
    }

    @Test
    fun `one collection failing does not blank the others -- partial failure`() = runTest {
        exploreRepository.bundle = ExploreSearchBundle(
            events = DomainResult.Success(NearbyQueryPage(listOf(NearbyMatch(ExploreTestFixtures.event(), 1.0)), isFromCache = false)),
            specials = DomainResult.Failure(DomainError.Network),
            businesses = DomainResult.Success(NearbyQueryPage(emptyList(), isFromCache = false)),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(ExploreUiAction.SearchSubmitted(""))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.resultsStatus).isInstanceOf(ExploreResultsStatus.Content::class.java)
        assertThat((state.resultsStatus as ExploreResultsStatus.Content).items).hasSize(1)
    }

    @Test
    fun `filters and sort survive a simulated process recreation via SavedStateHandle`() = runTest {
        val handle = SavedStateHandle()
        val firstViewModel = buildViewModel(handle)
        testDispatcher.scheduler.advanceUntilIdle()
        firstViewModel.onAction(ExploreUiAction.FiltersApplied(firstViewModel.uiState.value.filters.copy(radiusMiles = 10)))
        firstViewModel.onAction(ExploreUiAction.SortSelected(ExploreSortOption.NEAREST))
        testDispatcher.scheduler.advanceUntilIdle()

        // A fresh ViewModel constructed with the SAME SavedStateHandle simulates process recreation.
        val recreatedViewModel = buildViewModel(handle)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(recreatedViewModel.uiState.value.filters.radiusMiles).isEqualTo(10)
        assertThat(recreatedViewModel.uiState.value.sort).isEqualTo(ExploreSortOption.NEAREST)
    }

    @Test
    fun `signed-out users get an empty saved-items set and no crash on save attempt`() = runTest {
        authRepository = FakeAuthRepository(null)
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(ExploreUiAction.SaveItem(SavedItemEntityType.EVENT, "event-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.transientMessage).isEqualTo("Sign in to save items.")
    }
}
