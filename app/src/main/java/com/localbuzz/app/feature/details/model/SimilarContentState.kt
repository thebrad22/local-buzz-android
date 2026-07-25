package com.localbuzz.app.feature.details.model

/**
 * Similar-content section state, shared by Event/Special detail's "Similar
 * Events"/"Similar Specials" rails. Deliberately collapses "the query
 * failed" and "there were no results" into the same [Unavailable] state —
 * the section simply doesn't render either way, per `APP_SPEC.md`: "never
 * let a similar-content failure break the main detail screen." There is no
 * `Error` case with a Retry action here on purpose; a failed best-effort
 * discovery aid isn't worth a second user-facing error surface on top of
 * the main document's own error handling.
 */
sealed interface SimilarContentState<out T> {
    data object Loading : SimilarContentState<Nothing>
    data class Content<T>(val items: List<T>) : SimilarContentState<T>
    data object Unavailable : SimilarContentState<Nothing>
}
