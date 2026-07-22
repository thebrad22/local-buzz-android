package com.localbuzz.app.feature.home

import com.localbuzz.app.core.model.Category

data class HomeUiState(
    val locationLabel: String = "Set your location",
    val selectedCategories: Set<Category> = emptySet(),
    val isRefreshing: Boolean = false,
)

sealed interface HomeUiAction {
    data class CategoryToggled(val category: Category) : HomeUiAction
    data object Refresh : HomeUiAction
}
