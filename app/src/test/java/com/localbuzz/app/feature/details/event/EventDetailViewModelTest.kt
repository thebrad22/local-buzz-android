package com.localbuzz.app.feature.details.event

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.firebase.AnalyticsLogger
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessVerificationRequestMethod
import com.localbuzz.app.domain.model.CachedValue
import com.localbuzz.app.domain.model.Cost
import com.localbuzz.app.domain.model.CostType
import com.localbuzz.app.domain.model.EngagementActionType
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.NearbyMatch
import com.localbuzz.app.domain.model.NearbyQueryPage
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EngagementRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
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
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private fun testEvent(
    id: String = "event-1",
    businessId: String? = "biz-1",
    status: EventStatus = EventStatus.PUBLISHED,
    category: EventCategory = EventCategory.FOOD,
) = Event(
    id = id, schemaVersion = 1, ownerUid = "owner-1", businessId = businessId, organizerName = null,
    title = "Sample Event", normalizedTitle = "sample event", description = "A description",
    category = category, imageUrl = null, venueName = "Venue", address = null,
    geo = GeoLocation(39.7, -104.9), geohash = "9xj", city = "Denver", state = "CO", country = "US",
    timezone = "America/Denver", startAt = Instant.parse("2026-08-01T20:00:00Z"), endAt = null,
    recurrence = null, cost = Cost(CostType.FREE), ticketUrl = null, familyFriendly = true,
    ageRestriction = null, capacity = null, sourceType = SourceType.BUSINESS, sourceUrl = null,
    sourceName = null, sourceRetrievedAt = null, sourceConfidence = null,
    verificationStatus = EventVerificationStatus.BUSINESS_VERIFIED, status = status, sponsored = false,
    popularityScore = 0.0, createdAt = null, updatedAt = null, publishedAt = null, cancelledAt = null,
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

private class FakeEventRepository(initial: DomainResult<CachedValue<Event>>) : EventRepository {
    val eventFlow = MutableStateFlow(initial)
    var similarResult: DomainResult<List<NearbyMatch<Event>>> = DomainResult.Success(emptyList())
    override suspend fun getEvent(eventId: String) = error("not needed")
    override fun observeEvent(eventId: String): Flow<DomainResult<CachedValue<Event>>> = eventFlow
    override suspend fun createEvent(
        ownerUid: String, businessId: String?, organizerName: String?, title: String, normalizedTitle: String,
        description: String?, category: EventCategory, imageUrl: String?, venueName: String?, address: Address?,
        geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?, timezone: String?,
        startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?, familyFriendly: Boolean?,
        ageRestriction: String?, capacity: Int?,
    ) = error("not needed")
    override suspend fun createDiscoveredEvent(
        ownerUid: String, title: String, normalizedTitle: String, description: String?, category: EventCategory,
        organizerName: String?, venueName: String?, geo: GeoLocation, geohash: String, city: String?, state: String?,
        country: String?, startAt: Instant, endAt: Instant?, cost: Cost?, ticketUrl: String?,
        sourceUrl: String, sourceName: String, confidence: Double,
    ) = error("not needed")
    override suspend fun publishEvent(eventId: String) = error("not needed")
    override suspend fun cancelEvent(eventId: String) = error("not needed")
    override suspend fun queryPublishedEventsNear(
        centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: EventCategory?, limit: Int,
    ) = error("not needed")
    override suspend fun getSimilarEvents(
        eventId: String, category: EventCategory, centerLatitude: Double, centerLongitude: Double,
        radiusMiles: Double, limit: Int,
    ) = similarResult
    override suspend fun getPublishedEventsForBusiness(businessId: String, limit: Int) = error("not needed")
}

private class FakeBusinessRepository : BusinessRepository {
    var businessResult: DomainResult<Business> = DomainResult.Failure(DomainError.NotFound)
    override suspend fun getBusiness(businessId: String) = businessResult
    override fun observeBusiness(businessId: String) = error("not needed")
    override suspend fun createBusiness(
        ownerUid: String, name: String, normalizedName: String, slug: String, category: String,
        description: String?, email: String?, phone: String?, websiteUrl: String?, socialLinks: SocialLinks,
        address: Address?, geo: GeoLocation?, geohash: String?, city: String?, state: String?, country: String?,
        timezone: String?,
    ) = error("not needed")
    override suspend fun createDiscoveredBusiness(
        ownerUid: String, name: String, normalizedName: String, slug: String, category: String,
        description: String?, email: String?, phone: String?, websiteUrl: String?,
        geo: GeoLocation, geohash: String, city: String?, state: String?, country: String?,
        sourceUrl: String, sourceName: String, confidence: Double, hours: BusinessHours?,
    ) = error("not needed")
    override suspend fun updateBusinessProfile(
        businessId: String, name: String?, description: String?, email: String?, phone: String?,
        websiteUrl: String?, socialLinks: SocialLinks?, address: Address?, logoUrl: String?, coverImageUrl: String?,
    ) = error("not needed")
    override suspend fun queryActiveBusinessesNear(
        centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, category: String?, limit: Int,
    ) = error("not needed")
    override suspend fun submitVerificationRequest(
        businessId: String, requesterUid: String, method: BusinessVerificationRequestMethod,
        businessEmail: String?, businessPhone: String?, evidenceStoragePath: String?, notes: String?,
    ) = error("not needed")
    override suspend fun getActiveEventsForBusiness(businessId: String, limit: Int) = error("not needed")
    override suspend fun getActiveSpecialsForBusiness(businessId: String, limit: Int) = error("not needed")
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
    override suspend fun createReport(reporterUid: String, entityType: ReportEntityType, entityId: String, reason: String, details: String?) = createResult
    override suspend fun getMyReport(reportId: String): DomainResult<Report> = error("not needed")
}

private class FakeEngagementRepository : EngagementRepository {
    val recorded = mutableListOf<EngagementActionType>()
    override suspend fun recordEngagement(
        entityType: SavedItemEntityType, entityId: String, actionType: EngagementActionType,
        businessId: String?, idempotencyKey: String?,
    ): DomainResult<Unit> {
        recorded += actionType
        return DomainResult.Success(Unit)
    }
}

private class FakeHomeLocationStore : HomeLocationStore {
    override suspend fun loadActiveLocation() = null
    override suspend fun saveActiveLocation(selection: com.localbuzz.app.domain.model.LocationSelection) = Unit
    override suspend fun clearActiveLocation() = Unit
    override suspend fun loadActiveRadiusMiles() = 25
    override suspend fun saveActiveRadiusMiles(radiusMiles: Int) = Unit
    override suspend fun loadRecentLocations() = emptyList<com.localbuzz.app.domain.model.LocationSelection>()
    override suspend fun addRecentLocation(selection: com.localbuzz.app.domain.model.LocationSelection) = Unit
    override suspend fun loadSelectedCategoryChipId() = "all"
    override suspend fun saveSelectedCategoryChipId(chipId: String) = Unit
    override suspend fun loadLastSuccessfulRefreshEpochMillis(): Long? = null
    override suspend fun saveLastSuccessfulRefreshEpochMillis(epochMillis: Long) = Unit
}

private class FakeAnalyticsLogger : AnalyticsLogger {
    override fun logEvent(name: String, params: Map<String, String>) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2026-07-24T20:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(
        eventResult: DomainResult<CachedValue<Event>> = DomainResult.Success(CachedValue(testEvent(), false)),
        uid: String? = "user-1",
        eventRepo: FakeEventRepository = FakeEventRepository(eventResult),
        businessRepo: FakeBusinessRepository = FakeBusinessRepository(),
        savedItemRepo: FakeSavedItemRepository = FakeSavedItemRepository(),
        reportRepo: FakeReportRepository = FakeReportRepository(),
        engagementRepo: FakeEngagementRepository = FakeEngagementRepository(),
    ): EventDetailViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1"))
        val authUser = uid?.let {
            AuthUser(uid = it, email = null, isEmailVerified = true, displayName = null, photoUrl = null, signInMethods = emptySet())
        }
        return EventDetailViewModel(
            savedStateHandle, eventRepo, businessRepo, savedItemRepo, reportRepo, engagementRepo,
            FakeAuthRepository(authUser), FakeHomeLocationStore(), FakeAnalyticsLogger(), clock,
        )
    }

    @Test
    fun `loads an event successfully`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.event?.id).isEqualTo("event-1")
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    @Test
    fun `a not-found event resolves to unavailable, not a retryable error`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel(eventResult = DomainResult.Failure(DomainError.NotFound))
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isUnavailable).isTrue()
    }

    @Test
    fun `cached document sets isShowingCachedData`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel(eventResult = DomainResult.Success(CachedValue(testEvent(), true)))
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isShowingCachedData).isTrue()
    }

    @Test
    fun `cancelled event reports CANCELLED availability`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel(eventResult = DomainResult.Success(CachedValue(testEvent(status = EventStatus.CANCELLED), false)))
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.availability).isEqualTo(EventAvailability.CANCELLED)
    }

    @Test
    fun `save succeeds optimistically and records a SAVE engagement`() = runTest(dispatcher.scheduler) {
        val engagementRepo = FakeEngagementRepository()
        val viewModel = buildViewModel(engagementRepo = engagementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventDetailAction.ToggleSave)
        assertThat(viewModel.uiState.value.isSaved).isTrue()
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isSavePending).isFalse()
        assertThat(engagementRepo.recorded).contains(EngagementActionType.SAVE)
    }

    @Test
    fun `save failure rolls back the optimistic update`() = runTest(dispatcher.scheduler) {
        val savedItemRepo = FakeSavedItemRepository().apply { saveResult = DomainResult.Failure(DomainError.Network) }
        val viewModel = buildViewModel(savedItemRepo = savedItemRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventDetailAction.ToggleSave)
        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isSaved).isFalse()
        assertThat(viewModel.uiState.value.transientMessage).isNotNull()
    }

    @Test
    fun `signed-out save shows a transient message instead of calling the repository`() = runTest(dispatcher.scheduler) {
        val savedItemRepo = FakeSavedItemRepository()
        val viewModel = buildViewModel(uid = null, savedItemRepo = savedItemRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventDetailAction.ToggleSave)
        assertThat(viewModel.uiState.value.transientMessage).isEqualTo("Sign in to save events.")
        assertThat(viewModel.uiState.value.isSaved).isFalse()
    }

    @Test
    fun `similar-events failure resolves to Unavailable without blanking the main content`() = runTest(dispatcher.scheduler) {
        val eventRepo = FakeEventRepository(DomainResult.Success(CachedValue(testEvent(), false)))
        eventRepo.similarResult = DomainResult.Failure(DomainError.Network)
        val viewModel = buildViewModel(eventRepo = eventRepo)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.event).isNotNull()
        assertThat(viewModel.uiState.value.similarEvents).isInstanceOf(com.localbuzz.app.feature.details.model.SimilarContentState.Unavailable::class.java)
    }

    @Test
    fun `report submission succeeds and records a REPORT_SUBMITTED engagement`() = runTest(dispatcher.scheduler) {
        val engagementRepo = FakeEngagementRepository()
        val viewModel = buildViewModel(engagementRepo = engagementRepo)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventDetailAction.OpenReportSheet)
        viewModel.onAction(EventDetailAction.ReportReasonSelected("Spam"))
        viewModel.onAction(EventDetailAction.SubmitReport)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.reportSheet?.didSubmit).isTrue()
        assertThat(engagementRepo.recorded).contains(EngagementActionType.REPORT_SUBMITTED)
    }

    @Test
    fun `report cannot be submitted without selecting a reason`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(EventDetailAction.OpenReportSheet)
        viewModel.onAction(EventDetailAction.SubmitReport)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.reportSheet?.didSubmit).isFalse()
    }
}
