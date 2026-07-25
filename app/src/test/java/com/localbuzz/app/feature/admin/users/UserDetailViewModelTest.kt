package com.localbuzz.app.feature.admin.users

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.feature.admin.FakeAdminRepository
import com.localbuzz.app.feature.admin.testUserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UserDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun buildViewModel(repo: FakeAdminRepository, uid: String = "target-uid") =
        UserDetailViewModel(SavedStateHandle(mapOf("uid" to uid)), repo)

    @Test
    fun `loads the target user and flags whether it is the caller's own account`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            userResult = DomainResult.Success(testUserAccount(uid = "other-uid"))
        }
        val viewModel = buildViewModel(repo, uid = "other-uid")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.user?.uid).isEqualTo("other-uid")
        assertThat(viewModel.uiState.value.isSelf).isFalse()
    }

    @Test
    fun `isSelf is true when the target uid matches the signed-in admin`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            userResult = DomainResult.Success(testUserAccount(uid = "admin-1"))
        }
        val viewModel = buildViewModel(repo, uid = "admin-1")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isSelf).isTrue()
    }

    @Test
    fun `requestSuspend on another account does not show the self-suspension dialog`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            userResult = DomainResult.Success(testUserAccount(uid = "other-uid"))
        }
        val viewModel = buildViewModel(repo, uid = "other-uid")
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.requestSuspend()

        assertThat(viewModel.uiState.value.showSelfSuspensionConfirmation).isFalse()
    }

    @Test
    fun `requestSuspend on the caller's own account shows the self-suspension dialog`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            userResult = DomainResult.Success(testUserAccount(uid = "admin-1"))
        }
        val viewModel = buildViewModel(repo, uid = "admin-1")
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.requestSuspend()

        assertThat(viewModel.uiState.value.showSelfSuspensionConfirmation).isTrue()
    }

    @Test
    fun `suspend on a self-target passes confirmSelf through to the repository`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            userResult = DomainResult.Success(testUserAccount(uid = "admin-1"))
        }
        val viewModel = buildViewModel(repo, uid = "admin-1")
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.suspend(reason = "testing", confirmSelf = true)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repo.lastSuspendConfirmSelfSuspension).isTrue()
        assertThat(viewModel.uiState.value.didComplete).isTrue()
    }

    @Test
    fun `suspend on another account never sends confirmSelfSuspension`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            currentUid = "admin-1"
            userResult = DomainResult.Success(testUserAccount(uid = "other-uid"))
        }
        val viewModel = buildViewModel(repo, uid = "other-uid")
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.suspend(reason = "spam")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(repo.lastSuspendConfirmSelfSuspension).isNull()
    }

    @Test
    fun `suspend failure surfaces an error and does not complete`() = runTest(dispatcher.scheduler) {
        val repo = FakeAdminRepository().apply {
            userResult = DomainResult.Success(testUserAccount(uid = "other-uid"))
            suspendAccountResult = DomainResult.Failure(DomainError.BackendUnavailable)
        }
        val viewModel = buildViewModel(repo, uid = "other-uid")
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.suspend(reason = "spam")
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.didComplete).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }
}
