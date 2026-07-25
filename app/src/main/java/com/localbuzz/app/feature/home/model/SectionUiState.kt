package com.localbuzz.app.feature.home.model

import com.localbuzz.app.domain.error.DomainError

/**
 * One Home feed section's state, independent of every other section — a
 * failed/empty/loading "Nearby Specials" query must never blank out
 * "Happening Today" (`APP_SPEC.md`: "avoid one section failure blanking the
 * entire Home screen").
 */
sealed interface SectionUiState<out T> {
    data object Loading : SectionUiState<Nothing>
    data class Content<T>(val items: List<T>, val hasMore: Boolean = false) : SectionUiState<T>
    data object Empty : SectionUiState<Nothing>
    data class Error(val error: DomainError) : SectionUiState<Nothing>

    companion object {
        fun <T> fromItems(items: List<T>, hasMore: Boolean = false): SectionUiState<T> =
            if (items.isEmpty()) Empty else Content(items, hasMore)
    }
}
