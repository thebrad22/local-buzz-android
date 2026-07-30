package com.localbuzz.app.feature.account.blockedusers

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.FakeBlockRepository
import com.localbuzz.app.feature.account.FakePublicProfileRepository
import com.localbuzz.app.feature.account.testBlock
import com.localbuzz.app.feature.account.testPublicProfile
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
class BlockedUsersViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(
        blockRepository: FakeBlockRepository = FakeBlockRepository(),
        publicProfileRepository: FakePublicProfileRepository = FakePublicProfileRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ) = BlockedUsersViewModel(authRepository, blockRepository, publicProfileRepository)

    @Test
    fun `loads and resolves blocked users`() = runTest(dispatcher.scheduler) {
        val blockRepository = FakeBlockRepository().apply {
            blockedUsersFlow.value = DomainResult.Success(listOf(testBlock(blockedUid = "blocked-1")))
        }
        val publicProfileRepository = FakePublicProfileRepository().apply {
            publicProfileResult = DomainResult.Success(testPublicProfile(uid = "blocked-1", displayName = "Sam"))
        }
        val viewModel = buildViewModel(blockRepository, publicProfileRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.blockedUsers).hasSize(1)
        assertThat(viewModel.uiState.value.blockedUsers.first().displayName).isEqualTo("Sam")
        assertThat(viewModel.uiState.value.blockedUsers.first().isUnresolvable).isFalse()
    }

    @Test
    fun `an unresolvable blocked user is shown safely, not dropped`() = runTest(dispatcher.scheduler) {
        val blockRepository = FakeBlockRepository().apply {
            blockedUsersFlow.value = DomainResult.Success(listOf(testBlock(blockedUid = "deleted-user")))
        }
        val publicProfileRepository = FakePublicProfileRepository().apply {
            publicProfileResult = DomainResult.Failure(DomainError.NotFound)
        }
        val viewModel = buildViewModel(blockRepository, publicProfileRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.blockedUsers).hasSize(1)
        assertThat(viewModel.uiState.value.blockedUsers.first().isUnresolvable).isTrue()
        assertThat(viewModel.uiState.value.blockedUsers.first().displayName).isEqualTo("Unavailable user")
    }

    @Test
    fun `unblock requires confirmation before calling the repository`() = runTest(dispatcher.scheduler) {
        val blockRepository = FakeBlockRepository().apply {
            blockedUsersFlow.value = DomainResult.Success(listOf(testBlock(blockedUid = "blocked-1")))
        }
        val viewModel = buildViewModel(blockRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BlockedUsersUiAction.UnblockRequested("blocked-1"))
        assertThat(viewModel.uiState.value.pendingUnblockUid).isEqualTo("blocked-1")
        assertThat(blockRepository.unblockCalls).isEmpty()

        viewModel.onAction(BlockedUsersUiAction.UnblockConfirmed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(blockRepository.unblockCalls).containsExactly("blocked-1")
        assertThat(viewModel.uiState.value.pendingUnblockUid).isNull()
    }

    @Test
    fun `dismissing the confirmation never calls the repository`() = runTest(dispatcher.scheduler) {
        val blockRepository = FakeBlockRepository().apply {
            blockedUsersFlow.value = DomainResult.Success(listOf(testBlock(blockedUid = "blocked-1")))
        }
        val viewModel = buildViewModel(blockRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BlockedUsersUiAction.UnblockRequested("blocked-1"))
        viewModel.onAction(BlockedUsersUiAction.UnblockDismissed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.pendingUnblockUid).isNull()
        assertThat(blockRepository.unblockCalls).isEmpty()
    }

    @Test
    fun `unblock failure surfaces an error message that can be dismissed`() = runTest(dispatcher.scheduler) {
        val blockRepository = FakeBlockRepository().apply {
            blockedUsersFlow.value = DomainResult.Success(listOf(testBlock(blockedUid = "blocked-1")))
            unblockResult = DomainResult.Failure(DomainError.Offline)
        }
        val viewModel = buildViewModel(blockRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(BlockedUsersUiAction.UnblockRequested("blocked-1"))
        viewModel.onAction(BlockedUsersUiAction.UnblockConfirmed)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        viewModel.onAction(BlockedUsersUiAction.ErrorShown)
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }
}
