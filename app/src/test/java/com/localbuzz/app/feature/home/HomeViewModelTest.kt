package com.localbuzz.app.feature.home

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.core.model.Category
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
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `toggling a category twice clears the selection`() {
        val viewModel = HomeViewModel()
        viewModel.onAction(HomeUiAction.CategoryToggled(Category.FOOD_AND_DRINK))
        assertThat(viewModel.uiState.value.selectedCategories).containsExactly(Category.FOOD_AND_DRINK)

        viewModel.onAction(HomeUiAction.CategoryToggled(Category.FOOD_AND_DRINK))
        assertThat(viewModel.uiState.value.selectedCategories).isEmpty()
    }

    @Test
    fun `refresh flips isRefreshing back to false when it completes`() = runTest {
        val viewModel = HomeViewModel()
        viewModel.onAction(HomeUiAction.Refresh)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isRefreshing).isFalse()
    }
}
