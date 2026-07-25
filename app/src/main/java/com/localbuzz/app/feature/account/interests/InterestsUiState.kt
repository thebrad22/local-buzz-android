package com.localbuzz.app.feature.account.interests

import com.localbuzz.app.domain.model.InterestCategory

data class InterestsUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val saveSucceeded: Boolean = false,
) {
    val allCategories: List<InterestCategory> get() = InterestCategory.entries
    val canSave: Boolean get() = !isSaving
}

sealed interface InterestsUiAction {
    data class Toggled(val category: InterestCategory) : InterestsUiAction
    data object SelectAll : InterestsUiAction
    data object ClearAll : InterestsUiAction
    data object Save : InterestsUiAction
    data object ErrorShown : InterestsUiAction
}
