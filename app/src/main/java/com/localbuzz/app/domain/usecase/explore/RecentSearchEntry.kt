package com.localbuzz.app.domain.usecase.explore

import java.time.Instant

/**
 * A remembered search. Stores only search text, an approximate destination
 * label, the selected result type, and a timestamp -- never exact
 * residential coordinates (matches `DATA_MODEL.md`'s privacy posture,
 * extended to local search history).
 */
data class RecentSearchEntry(
    val id: String,
    val searchText: String,
    val destinationLabel: String?,
    val resultType: ExploreResultType?,
    val timestamp: Instant,
) {
    companion object {
        const val MAX_ENTRIES = 10
    }
}
