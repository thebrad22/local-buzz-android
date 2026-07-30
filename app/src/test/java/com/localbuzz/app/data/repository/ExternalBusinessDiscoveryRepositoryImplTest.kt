package com.localbuzz.app.data.repository

import com.google.common.truth.Truth.assertThat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.localbuzz.app.core.firebase.FakeFirebaseAvailability
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryCandidateValidator
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryQuotaClient
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryQuotaConsumeResult
import com.localbuzz.app.data.datasource.businessdiscovery.BusinessDiscoveryRegisteredExclusion
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.FakeBusinessExtractionProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.FakeGroundedBusinessSearchProvider
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessCandidate
import dagger.Lazy
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate

/**
 * Orchestration tests for [ExternalBusinessDiscoveryRepositoryImpl] against
 * the fake Gemini providers ([FakeGroundedBusinessSearchProvider]/
 * [FakeBusinessExtractionProvider], ported from `fakeBusinessDiscoveryProviders.ts`)
 * plus mocked Firestore-backed collaborators — verifies the same
 * order/branches as `discoverExternalBusinessesHandler` in
 * `discoverExternalBusinesses.ts`. Suspend methods are stubbed with plain
 * `whenever(...).thenReturn(...)` from inside each `runTest` body, matching
 * [com.localbuzz.app.feature.business.discovery.BusinessDiscoveryViewModelTest]'s
 * own established convention for this codebase.
 */
class ExternalBusinessDiscoveryRepositoryImplTest {

    private val request = BusinessDiscoverySearchRequest(
        destinationLabel = "Denver, CO",
        destinationGeo = GeoLocation(latitude = 39.7392, longitude = -104.9903),
    )

    private fun quotaState(used: Int = 1, limit: Int = 5) =
        BusinessDiscoveryQuotaState(used = used, limit = limit, remaining = limit - used, resetDate = LocalDate.of(2026, 8, 8))

    private fun signedInAuth(uid: String = "user-1"): Lazy<FirebaseAuth> {
        val user = mock<FirebaseUser>()
        whenever(user.uid).thenReturn(uid)
        val auth = mock<FirebaseAuth>()
        whenever(auth.currentUser).thenReturn(user)
        return Lazy { auth }
    }

    private suspend fun defaultQuotaClient(): BusinessDiscoveryQuotaClient {
        val quotaClient = mock<BusinessDiscoveryQuotaClient>()
        whenever(quotaClient.peek(any())).thenReturn(quotaState(used = 0))
        whenever(quotaClient.tryConsume(any())).thenReturn(BusinessDiscoveryQuotaConsumeResult(allowed = true, state = quotaState(used = 1)))
        return quotaClient
    }

    private suspend fun passthroughExclusion(): BusinessDiscoveryRegisteredExclusion {
        val exclusion = mock<BusinessDiscoveryRegisteredExclusion>()
        whenever(exclusion.exclude(any(), any(), any(), any())).thenAnswer { it.arguments[0] }
        return exclusion
    }

    /** No default for [quotaClient]/[registeredExclusion] -- Kotlin disallows suspend calls in default parameter values, so every call site passes [defaultQuotaClient]/[passthroughExclusion] (or its own stubbed mock) explicitly. */
    private fun buildRepository(
        authLazy: Lazy<FirebaseAuth> = signedInAuth(),
        searchProvider: FakeGroundedBusinessSearchProvider = FakeGroundedBusinessSearchProvider(),
        quotaClient: BusinessDiscoveryQuotaClient,
        registeredExclusion: BusinessDiscoveryRegisteredExclusion,
        businessRepository: BusinessRepository = mock(),
        geocodingRepository: GeocodingRepository = mock(),
        eventDiscoveryRepository: ExternalEventDiscoveryRepositoryImpl = mock(),
    ) = ExternalBusinessDiscoveryRepositoryImpl(
        firebaseAvailability = FakeFirebaseAvailability(isConfigured = true),
        authLazy = authLazy,
        dispatcherProvider = FakeDispatcherProvider(),
        searchProvider = searchProvider,
        extractionProvider = FakeBusinessExtractionProvider(),
        candidateValidator = BusinessDiscoveryCandidateValidator(),
        registeredExclusion = registeredExclusion,
        quotaClient = quotaClient,
        businessRepository = businessRepository,
        geocodingRepository = geocodingRepository,
        eventDiscoveryRepository = eventDiscoveryRepository,
    )

    @Test
    fun `not authenticated returns NotAuthenticated without touching quota`() = runTest {
        val notSignedIn = Lazy { mock<FirebaseAuth>().also { whenever(it.currentUser).thenReturn(null) } }
        val repository = buildRepository(authLazy = notSignedIn, quotaClient = defaultQuotaClient(), registeredExclusion = passthroughExclusion())

        val result = repository.searchBusinesses(request)

        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.NotAuthenticated))
    }

    @Test
    fun `blank destination label is a validation failure`() = runTest {
        val repository = buildRepository(quotaClient = defaultQuotaClient(), registeredExclusion = passthroughExclusion())
        val result = repository.searchBusinesses(request.copy(destinationLabel = ""))

        assertThat(result).isInstanceOf(DomainResult.Failure::class.java)
        assertThat((result as DomainResult.Failure).error).isInstanceOf(DomainError.Validation::class.java)
    }

    @Test
    fun `service not configured is reported without consuming quota`() = runTest {
        val quotaClient = mock<BusinessDiscoveryQuotaClient>()
        whenever(quotaClient.peek(any())).thenReturn(quotaState(used = 0))
        val repository = buildRepository(
            searchProvider = FakeGroundedBusinessSearchProvider(isConfigured = false),
            quotaClient = quotaClient,
            registeredExclusion = passthroughExclusion(),
        )

        val result = repository.searchBusinesses(request) as DomainResult.Success
        assertThat(result.value.status).isEqualTo(BusinessDiscoveryResultStatus.SERVICE_NOT_CONFIGURED)
        verify(quotaClient, never()).tryConsume(any())
    }

    @Test
    fun `quota exhausted on peek is surfaced as QuotaExceeded`() = runTest {
        val quotaClient = mock<BusinessDiscoveryQuotaClient>()
        whenever(quotaClient.peek(any())).thenReturn(quotaState(used = 5, limit = 5))
        val repository = buildRepository(quotaClient = quotaClient, registeredExclusion = passthroughExclusion())

        val result = repository.searchBusinesses(request)
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.QuotaExceeded))
    }

    @Test
    fun `a losing race on tryConsume is also surfaced as QuotaExceeded`() = runTest {
        val quotaClient = mock<BusinessDiscoveryQuotaClient>()
        whenever(quotaClient.peek(any())).thenReturn(quotaState(used = 4, limit = 5))
        whenever(quotaClient.tryConsume(any())).thenReturn(BusinessDiscoveryQuotaConsumeResult(allowed = false, state = quotaState(used = 5, limit = 5)))
        val repository = buildRepository(quotaClient = quotaClient, registeredExclusion = passthroughExclusion())

        val result = repository.searchBusinesses(request)
        assertThat(result).isEqualTo(DomainResult.Failure(DomainError.QuotaExceeded))
    }

    @Test
    fun `no grounded results is an honest empty status, quota still spent`() = runTest {
        val repository = buildRepository(quotaClient = defaultQuotaClient(), registeredExclusion = passthroughExclusion())
        val result = repository.searchBusinesses(request.copy(destinationLabel = "Nothing in nobusinessesfound")) as DomainResult.Success

        assertThat(result.value.status).isEqualTo(BusinessDiscoveryResultStatus.EMPTY)
        assertThat(result.value.candidates).isEmpty()
        assertThat(result.value.quota.used).isEqualTo(1)
    }

    @Test
    fun `a full pipeline run returns validated, deduped candidates as ok`() = runTest {
        val repository = buildRepository(quotaClient = defaultQuotaClient(), registeredExclusion = passthroughExclusion())
        val result = repository.searchBusinesses(request) as DomainResult.Success

        assertThat(result.value.status).isEqualTo(BusinessDiscoveryResultStatus.OK)
        assertThat(result.value.candidates.map { it.name }).containsExactly("Main Street Cafe", "Example Retail Shop")
        assertThat(result.value.fromCache).isFalse()
        assertThat(result.value.nextCacheCursor).isNull()
    }

    @Test
    fun `candidates matching an already-registered business are excluded as partial`() = runTest {
        val exclusion = mock<BusinessDiscoveryRegisteredExclusion>()
        whenever(exclusion.exclude(any(), any(), any(), any())).thenAnswer { invocation ->
            @Suppress("UNCHECKED_CAST")
            (invocation.arguments[0] as List<DiscoveredBusinessCandidate>).filter { it.name != "Main Street Cafe" }
        }
        val repository = buildRepository(quotaClient = defaultQuotaClient(), registeredExclusion = exclusion)

        val result = repository.searchBusinesses(request) as DomainResult.Success
        assertThat(result.value.status).isEqualTo(BusinessDiscoveryResultStatus.PARTIAL)
        assertThat(result.value.candidates.map { it.name }).containsExactly("Example Retail Shop")
    }
}
