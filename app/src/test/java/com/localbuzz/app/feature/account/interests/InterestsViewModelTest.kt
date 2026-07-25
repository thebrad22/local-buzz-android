package com.localbuzz.app.feature.account.interests

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.feature.account.FakeAuthRepository
import com.localbuzz.app.feature.account.FakeUserRepository
import com.localbuzz.app.feature.account.testPrivateProfile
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
class InterestsViewModelTest {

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
        userRepository: FakeUserRepository = FakeUserRepository(),
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ) = InterestsViewModel(authRepository, userRepository)

    @Test
    fun `loads existing interests`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository().apply {
            privateProfileResult = DomainResult.Success(testPrivateProfile(interests = listOf("food_drink", "live_music")))
        }
        val viewModel = buildViewModel(userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.selectedIds).containsExactly("food_drink", "live_music")
    }

    @Test
    fun `toggling a category adds and removes it`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(InterestsUiAction.Toggled(InterestCategory.SPORTS))
        assertThat(viewModel.uiState.value.selectedIds).contains("sports")

        viewModel.onAction(InterestsUiAction.Toggled(InterestCategory.SPORTS))
        assertThat(viewModel.uiState.value.selectedIds).doesNotContain("sports")
    }

    @Test
    fun `select all selects every category`() = runTest(dispatcher.scheduler) {
        val viewModel = buildViewModel()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(InterestsUiAction.SelectAll)

        assertThat(viewModel.uiState.value.selectedIds).hasSize(InterestCategory.entries.size)
    }

    @Test
    fun `save persists selection and marks success`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository()
        val viewModel = buildViewModel(userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(InterestsUiAction.Toggled(InterestCategory.WELLNESS))
        viewModel.onAction(InterestsUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.saveSucceeded).isTrue()
        assertThat(userRepository.updatePrivateProfileCalls).hasSize(1)
    }

    @Test
    fun `failed save restores the previous selection`() = runTest(dispatcher.scheduler) {
        val userRepository = FakeUserRepository().apply {
            privateProfileResult = DomainResult.Success(testPrivateProfile(interests = listOf("food_drink")))
            updatePrivateProfileResult = DomainResult.Failure(DomainError.Offline)
        }
        val viewModel = buildViewModel(userRepository)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onAction(InterestsUiAction.ClearAll)
        viewModel.onAction(InterestsUiAction.Toggled(InterestCategory.TRAVEL))
        viewModel.onAction(InterestsUiAction.Save)
        dispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.selectedIds).containsExactly("food_drink")
    }
}
