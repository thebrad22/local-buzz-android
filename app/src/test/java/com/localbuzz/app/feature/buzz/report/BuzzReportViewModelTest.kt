package com.localbuzz.app.feature.buzz.report

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.Report
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.ReportRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric-backed — see `BuzzThreadViewModelTest`'s doc comment for why
 * plain-JVM `SavedStateHandle.toRoute<T>()` isn't reliable without it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BuzzReportViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private class FakeAuthRepository(private val uid: String?) : AuthRepository {
        override fun observeAuthState(): Flow<AuthState> = error("not needed")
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
        override fun currentUser(): AuthUser? = uid?.let { AuthUser(it, null, true, null, null, emptySet()) }
    }

    private class FakeReportRepository : ReportRepository {
        var createResult: DomainResult<String> = DomainResult.Success("report-1")
        var lastEntityType: ReportEntityType? = null
        var lastEntityId: String? = null
        var lastReason: String? = null
        override suspend fun createReport(reporterUid: String, entityType: ReportEntityType, entityId: String, reason: String, details: String?): DomainResult<String> {
            lastEntityType = entityType
            lastEntityId = entityId
            lastReason = reason
            return createResult
        }
        override suspend fun getMyReport(reportId: String): DomainResult<Report> = error("not needed")
    }

    private fun handle() = SavedStateHandle(mapOf("channelId" to "chan-1", "messageId" to "msg-1"))

    @Test
    fun `submitting without a selected reason is rejected`() = runTest {
        val viewModel = BuzzReportViewModel(handle(), FakeReportRepository(), FakeAuthRepository("me"), Clock.systemUTC())
        viewModel.onSubmit()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.didSubmit).isFalse()
    }

    @Test
    fun `submitting a valid report uses the buzz_message entity type`() = runTest {
        val reportRepository = FakeReportRepository()
        val viewModel = BuzzReportViewModel(handle(), reportRepository, FakeAuthRepository("me"), Clock.systemUTC())

        viewModel.onReasonSelected("Spam")
        viewModel.onSubmit()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didSubmit).isTrue()
        assertThat(reportRepository.lastEntityType).isEqualTo(ReportEntityType.BUZZ_MESSAGE)
        assertThat(reportRepository.lastReason).isEqualTo("Spam")
        assertThat(reportRepository.lastEntityId).isEqualTo("msg-1")
    }

    @Test
    fun `a second submission within the cooldown window is blocked`() = runTest {
        val fixedClock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        val viewModel = BuzzReportViewModel(handle(), FakeReportRepository(), FakeAuthRepository("me"), fixedClock)

        viewModel.onReasonSelected("Spam")
        viewModel.onSubmit()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.didSubmit).isTrue()

        // A second, distinct submit attempt within the same instant (cooldown window) should be blocked.
        viewModel.onDetailsChanged("more details")
        viewModel.onSubmit()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.cooldownActive).isTrue()
    }

    @Test
    fun `submitting while signed out surfaces an error instead of crashing`() = runTest {
        val viewModel = BuzzReportViewModel(handle(), FakeReportRepository(), FakeAuthRepository(null), Clock.systemUTC())
        viewModel.onReasonSelected("Spam")
        viewModel.onSubmit()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }
}
