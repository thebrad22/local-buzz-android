package com.localbuzz.app.feature.explore

enum class ResultsViewMode { LIST, MAP }

enum class SortOption(val label: String) {
    RELEVANCE("Relevance"),
    DISTANCE("Distance"),
    DATE("Date"),
    POPULARITY("Popularity"),
}

data class ExploreUiState(
    val searchQuery: String = "",
    val quickFilterIds: Set<String> = emptySet(),
    val viewMode: ResultsViewMode = ResultsViewMode.LIST,
    val sortOption: SortOption = SortOption.RELEVANCE,
    val isFiltersSheetOpen: Boolean = false,
    val isSortMenuOpen: Boolean = false,
)

sealed interface ExploreUiAction {
    data class SearchQueryChanged(val value: String) : ExploreUiAction
    data class QuickFilterToggled(val id: String) : ExploreUiAction
    data class ViewModeChanged(val mode: ResultsViewMode) : ExploreUiAction
    data class SortOptionSelected(val option: SortOption) : ExploreUiAction
    data object OpenFiltersSheet : ExploreUiAction
    data object DismissFiltersSheet : ExploreUiAction
    data object OpenSortMenu : ExploreUiAction
    data object DismissSortMenu : ExploreUiAction
}
