package com.localbuzz.app.core.navigation

/**
 * Where Splash should send the user once startup resolves — the single,
 * shared decision point for every top-level transition (cold start, and
 * every post-action "resolve and route again" call: see
 * [com.localbuzz.app.data.repository.AuthAppStartStateRepository]'s doc
 * comment for why every screen bounces back through Splash instead of each
 * screen re-deriving this itself).
 */
enum class AppStartDestination {
    AUTHENTICATION,
    VERIFY_EMAIL,
    ONBOARDING,
    MAIN,
    ACCOUNT_STATUS,
    DELETION_PENDING,
}
