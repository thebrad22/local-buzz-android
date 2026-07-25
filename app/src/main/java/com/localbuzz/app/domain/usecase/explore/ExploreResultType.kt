package com.localbuzz.app.domain.usecase.explore

/** The three content kinds Explore can search across (`APP_SPEC.md` §4.2). */
enum class ExploreResultType(val label: String) {
    EVENTS("Events"),
    SPECIALS("Specials"),
    BUSINESSES("Businesses"),
}
