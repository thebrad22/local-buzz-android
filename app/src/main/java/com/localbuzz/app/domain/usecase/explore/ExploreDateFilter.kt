package com.localbuzz.app.domain.usecase.explore

import java.time.LocalDate

/** Any/Today/Tomorrow/This weekend/Custom range (`APP_SPEC.md` §4.2's filter set). */
sealed interface ExploreDateFilter {
    data object Any : ExploreDateFilter
    data object Today : ExploreDateFilter
    data object Tomorrow : ExploreDateFilter
    data object Weekend : ExploreDateFilter
    data class CustomRange(val startDate: LocalDate, val endDate: LocalDate) : ExploreDateFilter
}
