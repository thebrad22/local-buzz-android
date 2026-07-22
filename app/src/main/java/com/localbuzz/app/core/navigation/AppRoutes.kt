package com.localbuzz.app.core.navigation

import kotlinx.serialization.Serializable

/**
 * Centralized, typed navigation routes (Navigation Compose 2.8+ type-safe
 * routes backed by kotlinx.serialization). No feature screen should build a
 * raw route string — every destination is one of these types, so adding a
 * screen means adding one entry here rather than scattering strings across
 * the codebase.
 */
sealed interface AppRoute

@Serializable
data object SplashRoute : AppRoute

/** Authentication placeholder graph (APP_SPEC.md §3.2). Real Firebase Auth
 * wiring lands in a later chunk; these screens are visual/navigational only. */
object AuthRoutes {
    @Serializable
    data object Graph : AppRoute

    @Serializable
    data object Welcome : AppRoute

    @Serializable
    data object SignIn : AppRoute

    @Serializable
    data object CreateAccount : AppRoute

    @Serializable
    data object VerifyEmail : AppRoute

    @Serializable
    data object ResetPassword : AppRoute
}

/** Onboarding placeholder graph. Location is the only mandatory step per
 * PROJECT_STATE.md decision #9; the rest are skippable. */
object OnboardingRoutes {
    @Serializable
    data object Graph : AppRoute

    @Serializable
    data object NamePhoto : AppRoute

    @Serializable
    data object Location : AppRoute

    @Serializable
    data object SearchRadius : AppRoute

    @Serializable
    data object Interests : AppRoute

    @Serializable
    data object OptionalDetails : AppRoute

    @Serializable
    data object Notifications : AppRoute

    @Serializable
    data object Review : AppRoute

    @Serializable
    data object Completion : AppRoute
}

/** Main graph: the 5 bottom-nav destinations plus screens reached from them
 * that are not themselves bottom-nav destinations (business management,
 * subscription, saved items, trip creation, debug tooling). */
object MainRoutes {
    @Serializable
    data object Graph : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Explore : AppRoute

    @Serializable
    data object Buzz : AppRoute

    @Serializable
    data object Trips : AppRoute

    @Serializable
    data object Account : AppRoute
}

object BusinessRoutes {
    @Serializable
    data object MyBusinesses : AppRoute

    @Serializable
    data object Register : AppRoute

    @Serializable
    data class Dashboard(val businessId: String) : AppRoute

    @Serializable
    data object CreateEvent : AppRoute

    @Serializable
    data object CreateSpecial : AppRoute
}

@Serializable
data object SubscriptionRoute : AppRoute

@Serializable
data object SavedItemsRoute : AppRoute

@Serializable
data object CreateTripRoute : AppRoute

@Serializable
data object DebugInfoRoute : AppRoute

/** No status payload — `AccountStatusViewModel` observes the live account
 * document itself rather than trusting a navigation-time snapshot, so the
 * screen always reflects the current status (e.g. if an admin lifts a
 * suspension while this screen is open) instead of a value that could
 * already be stale by the time Splash resolved here. */
@Serializable
data object AccountStatusRoute : AppRoute

@Serializable
data object DeletionPendingRoute : AppRoute

/** Generic "coming later" destination for Account rows that don't have a
 * dedicated feature module yet (Notifications settings, Privacy & Security,
 * Help). Takes string resource IDs so configuration changes/localization
 * work without extra ViewModel plumbing. */
@Serializable
data class PlaceholderRoute(val titleRes: Int, val messageRes: Int) : AppRoute
