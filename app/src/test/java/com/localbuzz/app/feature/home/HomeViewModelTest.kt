package com.localbuzz.app.feature.home

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.billing.BillingConfigurationState
import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.core.billing.EntitlementStatus
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.datasource.eventdiscovery.LocationDiscoveryTrigger
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationMethod
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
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
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportStatus
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import com.localbuzz.app.domain.repository.UserRepository
import com.localbuzz.app.feature.home.model.HomeCategoryChip
import com.localbuzz.app.feature.home.model.HomeOfflineState
import com.localbuzz.app.feature.home.model.SectionUiState
import com.localbuzz.app.feature.home.ranking.RankHomeContentUseCase
import com.localbuzz.app.feature.home.usecase.HomeLocationController
import com.localbuzz.app.feature.home.usecase.LoadHomeFeedUseCase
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
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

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
    override suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) =
        error("not needed")
    override suspend fun updateUserAccountSelfService(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        onboardingComplete: Boolean?,
    ) = error("not needed")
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
    var saveResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var unsaveResult: DomainResult<Unit> = DomainResult.Success(Unit)
    override suspend fun saveItem(uid: String, entityType: SavedItemEntityType, entityId: String) = saveResult
    override suspend fun unsaveItem(uid: String, entityType: SavedItemEntityType, entityId: String) = unsaveResult
    override fun observeSavedItems(uid: String): Flow<DomainResult<List<SavedItem>>> = savedItems
}

private class FakeReportRepository : ReportRepository {
    var createResult: DomainResult<String> = DomainResult.Success("report-1")
    override suspend fun createReport(
        reporterUid: String,
        entityType: ReportEntityType,
        entityId: String,
        reason: String,
        details: String?,
    ) = createResult
    override suspend fun getMyReport(reportId: String): DomainResult<Report> = error("not needed")
}

private class FakeEntitlementRepository(initialProActive: Boolean) : EntitlementRepository {
    private val state = MutableStateFlow(
        EntitlementStatus(isProActive = initialProActive, configurationState = BillingConfigurationState.NOT_CONFIGURED),
    )
    override val entitlementStatus: Flow<EntitlementStatus> = state
    override suspend fun refresh() = Unit
    fun setProActive(value: Boolean) {
        state.value = state.value.copy(isProActive = value)
    }
}

private class FakeHomeLocationStore(initialLocation: LocationSelection? = null, initialRadius: Int? = null) : HomeLocationStore {
    var activeLocation: LocationSelection? = initialLocation
    var activeRadiusMiles: Int? = initialRadius
    var recentLocations: List<LocationSelection> = emptyList()
    var selectedCategoryChipId: String = "all"
    var lastRefreshMillis: Long? = null
    override suspend fun loadActiveLocation() = activeLocation
    override suspend fun saveActiveLocation(selection: LocationSelection) {
        activeLocation = selection
    }
    override suspend fun clearActiveLocation() {
        activeLocation = null
    }
    override suspend fun loadActiveRadiusMiles() = activeRadiusMiles
    override suspend fun saveActiveRadiusMiles(radiusMiles: Int) {
        activeRadiusMiles = radiusMiles
    }
    override suspend fun loadRecentLocations() = recentLocations
    override suspend fun addRecentLocation(selection: LocationSelection) {
        recentLocations = listOf(selection) + recentLocations
    }
    override suspend fun loadSelectedCategoryChipId() = selectedCategoryChipId
    override suspend fun saveSelectedCategoryChipId(chipId: String) {
        selectedCategoryChipId = chipId
    }
    override suspend fun loadLastSuccessfulRefreshEpochMillis() = lastRefreshMillis
    override suspend fun saveLastSuccessfulRefreshEpochMillis(epochMillis: Long) {
        lastRefreshMillis = epochMillis
    }
}

private class FakeLocationRepository : LocationRepository {
    var deviceLocationResult: LocationFetchResult = LocationFetchResult.Unavailable
    var searchResult: DomainResult<List<LocationSelection>> = DomainResult.Success(emptyList())
    override suspend fun getCurrentDeviceLocation() = deviceLocationResult
    override suspend fun searchByQuery(query: String) = searchResult
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?) =
        testLocationSelection(label = city)
    override fun currentPermissionState() = LocationPermissionState.NOT_REQUESTED
}

private class FakeEventRepository : EventRepository {
    var nearbyResult: DomainResult<NearbyQueryPage<Event>> = DomainResult.Success(NearbyQueryPage(emptyList(), false))
    var lastLimit: Int? = null
    override suspend fun getEvent(eventId: String) = error("not needed")
    override suspend fun createEvent(
        ownerUid: String,
        businessId: String?,
        organizerName: String?,
        title: String,
        normalizedTitle: String,
        description: String?,
        category: EventCategory,
        imageUrl: String?,
        venueName: String?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
        startAt: Instant,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        familyFriendly: Boolean?,
        ageRestriction: String?,
        capacity: Int?,
    ) = error("not needed")
    override suspend fun createDiscoveredEvent(
        ownerUid: String,
        title: String,
        normalizedTitle: String,
        description: String?,
        category: EventCategory,
        organizerName: String?,
        venueName: String?,
        geo: GeoLocation,
        geohash: String,
        city: String?,
        state: String?,
        country: String?,
        startAt: Instant,
        endAt: Instant?,
        cost: Cost?,
        ticketUrl: String?,
        sourceUrl: String,
        sourceName: String,
        confidence: Double,
    ) = error("not needed")
    override suspend fun publishEvent(eventId: String) = error("not needed")
    override suspend fun cancelEvent(eventId: String) = error("not needed")
    override suspend fun queryPublishedEventsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: EventCategory?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Event>> {
        lastLimit = limit
        return nearbyResult
    }
    override fun observeEvent(eventId: String) = error("not needed")
    override suspend fun getSimilarEvents(
        eventId: String,
        category: EventCategory,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
    ) = error("not needed")
    override suspend fun getPublishedEventsForBusiness(businessId: String, limit: Int) = error("not needed")
}

private class FakeSpecialRepository : SpecialRepository {
    var nearbyResult: DomainResult<NearbyQueryPage<Special>> = DomainResult.Success(NearbyQueryPage(emptyList(), false))
    override suspend fun getSpecial(specialId: String) = error("not needed")
    override suspend fun createSpecial(
        ownerUid: String,
        businessId: String,
        title: String,
        normalizedTitle: String,
        description: String?,
        imageUrl: String?,
        originalPrice: Double?,
        offerPrice: Double?,
        currency: String?,
        couponCode: String?,
        terms: String?,
        startsAt: Instant,
        expiresAt: Instant,
        redemptionUrl: String?,
        redemptionInstructions: String?,
        inStore: Boolean,
        online: Boolean,
        quantityCap: Int?,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ) = error("not needed")
    override suspend fun publishSpecial(specialId: String) = error("not needed")
    override suspend fun queryPublishedSpecialsNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Special>> = nearbyResult
    override fun observeSpecial(specialId: String) = error("not needed")
    override suspend fun getSimilarSpecials(
        specialId: String,
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        limit: Int,
    ) = error("not needed")
    override suspend fun getPublishedSpecialsForBusiness(businessId: String, limit: Int) = error("not needed")
}

private class FakeBusinessRepository : BusinessRepository {
    var nearbyResult: DomainResult<NearbyQueryPage<Business>> = DomainResult.Success(NearbyQueryPage(emptyList(), false))
    override suspend fun getBusiness(businessId: String) = error("not needed")
    override suspend fun createBusiness(
        ownerUid: String,
        name: String,
        normalizedName: String,
        slug: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: SocialLinks,
        address: Address?,
        geo: GeoLocation?,
        geohash: String?,
        city: String?,
        state: String?,
        country: String?,
        timezone: String?,
    ) = error("not needed")
    override suspend fun createDiscoveredBusiness(
        ownerUid: String,
        name: String,
        normalizedName: String,
        slug: String,
        category: String,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        geo: GeoLocation,
        geohash: String,
        city: String?,
        state: String?,
        country: String?,
        sourceUrl: String,
        sourceName: String,
        confidence: Double,
        hours: BusinessHours?,
    ) = error("not needed")
    override suspend fun updateBusinessProfile(
        businessId: String,
        name: String?,
        description: String?,
        email: String?,
        phone: String?,
        websiteUrl: String?,
        socialLinks: SocialLinks?,
        address: Address?,
        logoUrl: String?,
        coverImageUrl: String?,
    ) = error("not needed")
    override suspend fun queryActiveBusinessesNear(
        centerLatitude: Double,
        centerLongitude: Double,
        radiusMiles: Double,
        category: String?,
        limit: Int,
    ): DomainResult<NearbyQueryPage<Business>> = nearbyResult
    override suspend fun submitVerificationRequest(
        businessId: String,
        requesterUid: String,
        method: BusinessVerificationRequestMethod,
        businessEmail: String?,
        businessPhone: String?,
        evidenceStoragePath: String?,
        notes: String?,
    ) = error("not needed")
    override fun observeBusiness(businessId: String) = error("not needed")
    override suspend fun getActiveEventsForBusiness(businessId: String, limit: Int) = error("not needed")
    override suspend fun getActiveSpecialsForBusiness(businessId: String, limit: Int) = error("not needed")
}

private class FakeAnalyticsLogger : AnalyticsLogger {
    val events = mutableListOf<String>()
    override fun logEvent(name: String, params: Map<String, String>) {
        events.add(name)
    }
}

private fun testLocationSelection(
    label: String = "Denver, CO",
    geo: GeoLocation? = GeoLocation(39.7392, -104.9903),
) = LocationSelection(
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

private fun testPrivateProfile(
    homeGeo: GeoLocation? = GeoLocation(39.7392, -104.9903),
    searchRadiusMiles: Int = 25,
    interests: List<String> = emptyList(),
) = PrivateProfile(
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
    searchRadiusMiles = searchRadiusMiles,
    interests = interests,
    notificationPreferences = NotificationPreferences(),
    recentLocationLabels = emptyList(),
    createdAt = null,
    updatedAt = null,
)

private fun testEvent(
    id: String = "event-1",
    title: String = "Sample Event (Demo)",
    startAt: Instant = Instant.parse("2026-07-24T18:00:00Z"),
    endAt: Instant? = null,
    status: EventStatus = EventStatus.PUBLISHED,
    sponsored: Boolean = false,
    category: EventCategory = EventCategory.FOOD,
) = Event(
    id = id, schemaVersion = 1, ownerUid = "owner", businessId = "biz-1", organizerName = "Demo Business",
    title = title, normalizedTitle = title.lowercase(), description = null, category = category, imageUrl = null,
    venueName = "Demo Venue", address = null, geo = GeoLocation(39.7392, -104.9903), geohash = "9xj64fk",
    city = "Denver", state = "CO", country = "US", timezone = "America/Denver", startAt = startAt, endAt = endAt,
    recurrence = null, cost = Cost(CostType.FREE), ticketUrl = null, familyFriendly = true, ageRestriction = null,
    capacity = null, sourceType = SourceType.BUSINESS, sourceUrl = null, sourceName = null, sourceRetrievedAt = null,
    sourceConfidence = null, verificationStatus = EventVerificationStatus.BUSINESS_VERIFIED, status = status,
    sponsored = sponsored, popularityScore = 10.0, createdAt = null, updatedAt = null, publishedAt = null, cancelledAt = null,
)

private fun testSpecial(
    id: String = "special-1",
    startsAt: Instant = Instant.parse("2026-07-20T00:00:00Z"),
    expiresAt: Instant = Instant.parse("2026-08-20T00:00:00Z"),
    sponsored: Boolean = false,
) = Special(
    id = id, schemaVersion = 1, ownerUid = "owner", businessId = "biz-1", title = "Sample Special (Demo)",
    normalizedTitle = "sample special demo", description = null, imageUrl = null, originalPrice = 20.0,
    offerPrice = 10.0, currency = "USD", couponCode = null, terms = null, startsAt = startsAt, expiresAt = expiresAt,
    redemptionUrl = null, redemptionInstructions = null, inStore = true, online = false, quantityCap = null,
    address = null, geo = GeoLocation(39.7392, -104.9903), geohash = "9xj64fk", city = "Denver", state = "CO",
    country = "US", timezone = "America/Denver", status = SpecialStatus.PUBLISHED, sponsored = sponsored,
    popularityScore = 5.0, createdAt = null, updatedAt = null, publishedAt = null,
)

private fun testBusiness(
    id: String = "business-1",
    createdAt: Instant? = Instant.parse("2026-07-01T00:00:00Z"),
) = Business(
    id = id, schemaVersion = 1, ownerUid = "owner", managerUids = emptyList(), name = "Sample Business (Demo)",
    normalizedName = "sample business demo", slug = "sample-business-demo", category = "food", description = null,
    email = null, phone = null, websiteUrl = null, socialLinks = SocialLinks(), address = null,
    geo = GeoLocation(39.7392, -104.9903), geohash = "9xj64fk", city = "Denver", state = "CO", country = "US",
    timezone = "America/Denver", hours = null, logoUrl = null, coverImageUrl = null,
    verificationStatus = BusinessVerificationStatus.VERIFIED, verificationMethod = BusinessVerificationMethod.MANUAL,
    status = BusinessStatus.ACTIVE, profileCompleteness = 80, createdAt = createdAt, updatedAt = null, publishedAt = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-07-24T12:00:00Z"), ZoneOffset.UTC)

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var userRepository: FakeUserRepository
    private lateinit var savedItemRepository: FakeSavedItemRepository
    private lateinit var reportRepository: FakeReportRepository
    private lateinit var entitlementRepository: FakeEntitlementRepository
    private lateinit var homeLocationStore: FakeHomeLocationStore
    private lateinit var locationRepository: FakeLocationRepository
    private lateinit var eventRepository: FakeEventRepository
    private lateinit var specialRepository: FakeSpecialRepository
    private lateinit var businessRepository: FakeBusinessRepository
    private lateinit var analyticsLogger: FakeAnalyticsLogger
    private lateinit var locationDiscoveryTrigger: LocationDiscoveryTrigger

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authRepository = FakeAuthRepository(AuthUser("uid-1", "person@example.com", true, "Jordan", null, emptySet()))
        userRepository = FakeUserRepository(DomainResult.Success(testPrivateProfile()))
        savedItemRepository = FakeSavedItemRepository()
        reportRepository = FakeReportRepository()
        entitlementRepository = FakeEntitlementRepository(initialProActive = false)
        homeLocationStore = FakeHomeLocationStore()
        locationRepository = FakeLocationRepository()
        eventRepository = FakeEventRepository()
        specialRepository = FakeSpecialRepository()
        businessRepository = FakeBusinessRepository()
        analyticsLogger = FakeAnalyticsLogger()
        locationDiscoveryTrigger = mock()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(): HomeViewModel {
        val homeLocationController = HomeLocationController(locationRepository, homeLocationStore, userRepository)
        val loadHomeFeedUseCase = LoadHomeFeedUseCase(eventRepository, specialRepository, businessRepository)
        val rankHomeContentUseCase = RankHomeContentUseCase()
        return HomeViewModel(
            authRepository = authRepository,
            userRepository = userRepository,
            savedItemRepository = savedItemRepository,
            reportRepository = reportRepository,
            entitlementRepository = entitlementRepository,
            homeLocationStore = homeLocationStore,
            homeLocationController = homeLocationController,
            loadHomeFeedUseCase = loadHomeFeedUseCase,
            rankHomeContentUseCase = rankHomeContentUseCase,
            analyticsLogger = analyticsLogger,
            locationDiscoveryTrigger = locationDiscoveryTrigger,
            clock = fixedClock,
        )
    }

    @Test
    fun `initial load populates recommended section from the profile default location`() = runTest {
        eventRepository.nearbyResult = DomainResult.Success(
            NearbyQueryPage(listOf(NearbyMatch(testEvent(), 1.0)), isFromCache = false),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isInitialLoading).isFalse()
        assertThat(state.activeLocation).isNotNull()
        assertThat(state.recommended).isInstanceOf(SectionUiState.Content::class.java)
        assertThat(state.offlineState).isEqualTo(HomeOfflineState.ONLINE_FRESH)
    }

    @Test
    fun `no configured location leaves sections empty instead of loading forever`() = runTest {
        userRepository.privateProfileResult = DomainResult.Success(testPrivateProfile(homeGeo = null))
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.activeLocation).isNull()
        assertThat(state.isInitialLoading).isFalse()
        assertThat(state.recommended).isEqualTo(SectionUiState.Empty)
    }

    @Test
    fun `one section failing does not blank sections that succeeded`() = runTest {
        eventRepository.nearbyResult = DomainResult.Success(
            NearbyQueryPage(listOf(NearbyMatch(testEvent(), 1.0)), isFromCache = false),
        )
        specialRepository.nearbyResult = DomainResult.Failure(DomainError.Network)
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.recommended).isInstanceOf(SectionUiState.Content::class.java)
        assertThat(state.specials).isInstanceOf(SectionUiState.Error::class.java)
    }

    @Test
    fun `total failure with no prior data reports offline with no cache`() = runTest {
        eventRepository.nearbyResult = DomainResult.Failure(DomainError.Offline)
        specialRepository.nearbyResult = DomainResult.Failure(DomainError.Offline)
        businessRepository.nearbyResult = DomainResult.Failure(DomainError.Offline)
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.offlineState).isEqualTo(HomeOfflineState.OFFLINE_NO_CACHE)
        assertThat(state.errorMessage).isNotNull()
    }

    @Test
    fun `cached results are reported as offline-cached, not fresh`() = runTest {
        eventRepository.nearbyResult = DomainResult.Success(
            NearbyQueryPage(listOf(NearbyMatch(testEvent(), 1.0)), isFromCache = true),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.offlineState).isEqualTo(HomeOfflineState.OFFLINE_CACHED)
    }

    @Test
    fun `sponsored events are excluded from ranking for active Pro users`() = runTest {
        entitlementRepository.setProActive(true)
        eventRepository.nearbyResult = DomainResult.Success(
            NearbyQueryPage(
                listOf(
                    NearbyMatch(testEvent(id = "organic-1", sponsored = false), 1.0),
                    NearbyMatch(testEvent(id = "sponsored-1", sponsored = true), 1.0),
                ),
                isFromCache = false,
            ),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val recommended = viewModel.uiState.value.recommended
        check(recommended is SectionUiState.Content)
        assertThat(recommended.items.map { it.feedItemId }).doesNotContain("event_sponsored-1")
    }

    @Test
    fun `sponsored events appear for free users`() = runTest {
        entitlementRepository.setProActive(false)
        eventRepository.nearbyResult = DomainResult.Success(
            NearbyQueryPage(listOf(NearbyMatch(testEvent(id = "sponsored-1", sponsored = true), 1.0)), isFromCache = false),
        )
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val recommended = viewModel.uiState.value.recommended
        check(recommended is SectionUiState.Content)
        assertThat(recommended.items.map { it.feedItemId }).contains("event_sponsored-1")
    }

    @Test
    fun `changing category persists the selection and re-queries`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.SelectCategory(HomeCategoryChip.FOOD))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.selectedCategory).isEqualTo(HomeCategoryChip.FOOD)
        assertThat(homeLocationStore.selectedCategoryChipId).isEqualTo("food")
    }

    @Test
    fun `changing radius clamps to the allowed range and re-queries`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.ChangeRadius(500))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.activeRadiusMiles).isEqualTo(HomeLocationController.MAX_RADIUS_MILES)
    }

    @Test
    fun `save is optimistic and rolls back on failure`() = runTest {
        savedItemRepository.saveResult = DomainResult.Failure(DomainError.Network)
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.SaveItem(SavedItemEntityType.EVENT, "event-1"))
        assertThat(viewModel.uiState.value.savedItemIds).contains("event_event-1")

        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.savedItemIds).doesNotContain("event_event-1")
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `save succeeds and stays applied`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.SaveItem(SavedItemEntityType.EVENT, "event-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.savedItemIds).contains("event_event-1")
    }

    @Test
    fun `report submission requires a reason before it can be submitted`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.OpenReportSheet(ReportEntityType.EVENT, "event-1"))
        viewModel.onAction(HomeUiAction.SubmitReport)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.reportSheet?.didSubmit).isFalse()
        assertThat(viewModel.uiState.value.reportSheet?.errorMessage).isNotNull()
    }

    @Test
    fun `report submission succeeds once a reason is selected`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.OpenReportSheet(ReportEntityType.EVENT, "event-1"))
        viewModel.onAction(HomeUiAction.ReportReasonSelected(ReportReasons.SPAM))
        viewModel.onAction(HomeUiAction.SubmitReport)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.reportSheet?.didSubmit).isTrue()
    }

    @Test
    fun `load more reveals additional cached results without a new query`() = runTest {
        val matches = (1..15).map { index -> NearbyMatch(testEvent(id = "event-$index"), index.toDouble()) }
        eventRepository.nearbyResult = DomainResult.Success(NearbyQueryPage(matches, isFromCache = false))
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val initialState = viewModel.uiState.value.recommended
        check(initialState is SectionUiState.Content)
        assertThat(initialState.items).hasSize(10)
        assertThat(initialState.hasMore).isTrue()

        viewModel.onAction(HomeUiAction.LoadMore(HomeSection.RECOMMENDED))
        val afterLoadMore = viewModel.uiState.value.recommended
        check(afterLoadMore is SectionUiState.Content)
        assertThat(afterLoadMore.items).hasSize(15)
        assertThat(afterLoadMore.hasMore).isFalse()
    }

    @Test
    fun `pull to refresh does not allow a second concurrent refresh`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(HomeUiAction.Refresh)
        viewModel.onAction(HomeUiAction.Refresh)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isRefreshing).isFalse()
        assertThat(analyticsLogger.events.count { it == "home_refreshed" }).isEqualTo(1)
    }

    @Test
    fun `selecting a new location triggers a weekly discovery check for it`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val selection = testLocationSelection(label = "Ithaca, NY", geo = GeoLocation(42.4440, -76.5019))
        viewModel.onAction(HomeUiAction.SelectLocation(selection))
        testDispatcher.scheduler.advanceUntilIdle()

        verify(locationDiscoveryTrigger).maybeTriggerWeeklyDiscovery("Ithaca, NY", GeoLocation(42.4440, -76.5019))
    }

    @Test
    fun `the initially resolved default location also triggers a weekly discovery check`() = runTest {
        val viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(locationDiscoveryTrigger).maybeTriggerWeeklyDiscovery(any(), eq(GeoLocation(39.7392, -104.9903)))
    }
}
