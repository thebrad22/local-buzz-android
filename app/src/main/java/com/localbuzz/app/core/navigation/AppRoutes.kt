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

    @Serializable
    data object Terms : AppRoute

    @Serializable
    data object Privacy : AppRoute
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

/**
 * Home's own sub-destinations (Chunk 5) — reached from a card tap or a
 * section's "See all" link. [HomeRoutes.SeeAll] reuses the Home screen's own
 * `HomeViewModel` (scoped to the `MainRoutes.Home` back-stack entry) rather
 * than re-fetching, so "See all" never re-queries Firestore.
 */
object HomeRoutes {
    @Serializable
    data object Notifications : AppRoute

    /** [sectionKey] is a [com.localbuzz.app.feature.home.HomeSection] name
     * string — kept as a plain `String` here (not the feature-layer enum
     * type itself) so `core/navigation` never depends on `feature/home`. */
    @Serializable
    data class SeeAll(val sectionKey: String) : AppRoute
}

/**
 * Buzz's own sub-destinations (Chunk C) — `MainRoutes.Buzz` itself covers
 * every entitlement/channel-loading/content state (`feature.buzz.BuzzUiState`),
 * so these are only the genuinely separate screens: a message's reply
 * thread, reporting a message, and the static community guidelines
 * (BUZZ.md §8a explains why there's no `Channel`/`SubscriptionRequired`
 * route here, unlike the chunk brief's literal list).
 */
object BuzzRoutes {
    @Serializable
    data class Thread(val channelId: String, val messageId: String) : AppRoute

    @Serializable
    data class Report(val channelId: String, val messageId: String) : AppRoute

    @Serializable
    data object Guidelines : AppRoute
}

/**
 * Full Event/Special/Business detail + report destinations (Chunk 6) —
 * registered directly on `MainScreen`'s single flat `NavHost` (the same one
 * Home/Explore/Buzz/Trips/Account/Saved all share), not nested inside any
 * one feature's sub-graph, since these are reachable from Home cards, Saved
 * items, a business's content lists, similar-content sections, and (later)
 * notifications/deep links — see `DETAIL_SCREENS.md`/`DEEP_LINKS.md`.
 */
@Serializable
data class EventDetailRoute(val eventId: String) : AppRoute

@Serializable
data class SpecialDetailRoute(val specialId: String) : AppRoute

@Serializable
data class BusinessDetailRoute(val businessId: String) : AppRoute

/** [entityType] is a [com.localbuzz.app.domain.model.ReportEntityType.value]
 * string ("event"/"special"/"business") — kept as plain `String` so
 * `core/navigation` doesn't depend on `domain/model` beyond what's already
 * pulled in transitively. */
@Serializable
data class ReportRoute(val entityType: String, val entityId: String) : AppRoute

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

/**
 * Account/Settings/Privacy sub-destinations (Chunk J) — `MainRoutes.Account`
 * itself is the home screen; every other row it lists (edit profile,
 * location, interests, notifications, subscription status, blocked users,
 * privacy/legal, help, feedback, about, data export, delete account) is one
 * of these. Replaces the previous `PlaceholderRoute` usage for Notifications/
 * Privacy/Help with real dedicated screens.
 */
object AccountRoutes {
    @Serializable
    data object EditProfile : AppRoute

    @Serializable
    data object Location : AppRoute

    @Serializable
    data object Interests : AppRoute

    // Notification *preference* settings deliberately has no route here —
    // that screen already exists in `feature/notifications/NotificationsRoutes.kt`
    // (`NotificationsSettingsRoute`), a different chunk's ownership. Account
    // home's "Notifications" row hands off to it via `accountGraph()`'s
    // `onOpenNotificationSettings` callback instead of a route in this file.

    @Serializable
    data object SubscriptionStatus : AppRoute

    @Serializable
    data object BlockedUsers : AppRoute

    @Serializable
    data object Privacy : AppRoute

    @Serializable
    data object Help : AppRoute

    @Serializable
    data object Feedback : AppRoute

    @Serializable
    data object About : AppRoute

    @Serializable
    data object DataExport : AppRoute

    @Serializable
    data object DeleteAccount : AppRoute
}
