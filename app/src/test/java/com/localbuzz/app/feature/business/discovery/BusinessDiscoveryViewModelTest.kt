package com.localbuzz.app.feature.business.discovery

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.repository.ExternalBusinessDiscoveryRepositoryImpl
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchResult
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryVerificationStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDate

private fun testCandidate(
    candidateId: String = "cand-1",
    verificationStatus: BusinessDiscoveryVerificationStatus = BusinessDiscoveryVerificationStatus.SOURCE_CONFIRMED,
) = DiscoveredBusinessCandidate(
    candidateId = candidateId,
    name = "Test Business",
    description = "A test business.",
    category = "cafe",
    address = "123 Main St",
    latitude = 39.7392,
    longitude = -104.9903,
    phone = "555-0100",
    email = null,
    websiteUrl = "https://example.com",
    sourceUrl = "https://example.com/listing",
    sourceName = "Test Source",
    sourceRetrievedAt = Instant.parse("2026-07-24T00:00:00Z"),
    confidence = 0.9,
    verificationStatus = verificationStatus,
)

private fun testQuota(used: Int = 1, limit: Int = 5) =
    BusinessDiscoveryQuotaState(used = used, limit = limit, remaining = limit - used, resetDate = LocalDate.of(2026, 8, 3))

@OptIn(ExperimentalCoroutinesApi::class)
class BusinessDiscoveryViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(
        discoveryRepo: ExternalBusinessDiscoveryRepositoryImpl,
        destinationLabel: String = "Denver, CO",
        latitude: Double = 39.7392,
        longitude: Double = -104.9903,
    ) = BusinessDiscoveryViewModel(
        SavedStateHandle(mapOf("destinationLabel" to destinationLabel, "latitude" to latitude, "longitude" to longitude)),
        discoveryRepo,
    )

    @Test
    fun `search populates candidates and quota state on success`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        val quota = testQuota(used = 2, limit = 5)
        whenever(discoveryRepo.searchBusinesses(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                BusinessDiscoverySearchResult(
                    status = BusinessDiscoveryResultStatus.OK,
                    candidates = listOf(testCandidate()),
                    message = null,
                    quota = quota,
                    fromCache = false,
                    nextCacheCursor = null,
                ),
            ),
        )
        val viewModel = buildViewModel(discoveryRepo)

        viewModel.onAction(BusinessDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.resultStatus).isEqualTo(BusinessDiscoveryResultStatus.OK)
        assertThat(state.candidates.map { it.candidateId }).containsExactly("cand-1")
        assertThat(state.quota?.used).isEqualTo(2)
        assertThat(state.isSearching).isFalse()
    }

    @Test
    fun `loading phases advance while a search is in flight and clear once it completes`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        // Real (virtual-time) delay so the phase-advancement job has time to run before the call
        // resolves, matching production -- a synchronously-resolving mock would let the outer
        // coroutine race straight past the phase job (see the identical event-discovery precedent).
        whenever(discoveryRepo.searchBusinesses(org.mockito.kotlin.any())).doSuspendableAnswer {
            kotlinx.coroutines.delay(10_000)
            DomainResult.Success(BusinessDiscoverySearchResult(BusinessDiscoveryResultStatus.OK, listOf(testCandidate()), null, testQuota(), false, null))
        }
        val viewModel = buildViewModel(discoveryRepo)

        viewModel.onAction(BusinessDiscoveryUiAction.Search)
        assertThat(viewModel.uiState.value.searchPhase).isEqualTo(BusinessDiscoverySearchPhase.CHECKING_CACHE)

        dispatcher.scheduler.advanceTimeBy(700)
        dispatcher.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.searchPhase).isEqualTo(BusinessDiscoverySearchPhase.SEARCHING_SOURCES)

        dispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.searchPhase).isNull()
        assertThat(viewModel.uiState.value.isSearching).isFalse()
    }

    @Test
    fun `service_not_configured status is surfaced without an error`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchBusinesses(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                BusinessDiscoverySearchResult(BusinessDiscoveryResultStatus.SERVICE_NOT_CONFIGURED, emptyList(), "Not set up yet.", testQuota(used = 0), false, null),
            ),
        )
        val viewModel = buildViewModel(discoveryRepo)

        viewModel.onAction(BusinessDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.resultStatus).isEqualTo(BusinessDiscoveryResultStatus.SERVICE_NOT_CONFIGURED)
        assertThat(state.searchError).isNull()
        assertThat(state.candidates).isEmpty()
    }

    @Test
    fun `an empty result is an honest no-results state, not an error`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchBusinesses(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                BusinessDiscoverySearchResult(BusinessDiscoveryResultStatus.EMPTY, emptyList(), "No businesses were found.", testQuota(), false, null),
            ),
        )
        val viewModel = buildViewModel(discoveryRepo)

        viewModel.onAction(BusinessDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.resultStatus).isEqualTo(BusinessDiscoveryResultStatus.EMPTY)
        assertThat(viewModel.uiState.value.searchError).isNull()
    }

    @Test
    fun `a quota-exceeded failure is surfaced as a searchError, not silently retried`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        whenever(discoveryRepo.searchBusinesses(org.mockito.kotlin.any())).thenReturn(DomainResult.Failure(DomainError.QuotaExceeded))
        val viewModel = buildViewModel(discoveryRepo)

        viewModel.onAction(BusinessDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.searchError).isEqualTo(DomainError.QuotaExceeded)
        assertThat(viewModel.uiState.value.candidates).isEmpty()
    }

    @Test
    fun `canSearch is false when quota is exhausted`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(discoveryRepo)
        assertThat(viewModel.uiState.value.canSearch).isTrue()

        whenever(discoveryRepo.searchBusinesses(org.mockito.kotlin.any())).thenReturn(
            DomainResult.Success(
                BusinessDiscoverySearchResult(BusinessDiscoveryResultStatus.EMPTY, emptyList(), null, testQuota(used = 5, limit = 5), false, null),
            ),
        )
        viewModel.onAction(BusinessDiscoveryUiAction.Search)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.canSearch).isFalse()
    }

    @Test
    fun `toggling a category adds and removes it from selectedCategories`() = runTest(dispatcher.scheduler) {
        val discoveryRepo = mock<ExternalBusinessDiscoveryRepositoryImpl>()
        val viewModel = buildViewModel(discoveryRepo)

        viewModel.onAction(BusinessDiscoveryUiAction.ToggleCategory("cafe"))
        assertThat(viewModel.uiState.value.selectedCategories).contains("cafe")

        viewModel.onAction(BusinessDiscoveryUiAction.ToggleCategory("cafe"))
        assertThat(viewModel.uiState.value.selectedCategories).doesNotContain("cafe")
    }
}
