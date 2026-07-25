package com.localbuzz.app.feature.account

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.AccountRoutes
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.feature.account.about.AboutRoute
import com.localbuzz.app.feature.account.blockedusers.BlockedUsersRoute
import com.localbuzz.app.feature.account.delete.AccountDeletionRoute
import com.localbuzz.app.feature.account.editprofile.EditProfileRoute
import com.localbuzz.app.feature.account.export.DataExportRoute
import com.localbuzz.app.feature.account.feedback.FeedbackRoute
import com.localbuzz.app.feature.account.help.HelpRoute
import com.localbuzz.app.feature.account.interests.InterestsRoute
import com.localbuzz.app.feature.account.location.LocationSettingsRoute
import com.localbuzz.app.feature.account.privacy.PrivacyRoute
import com.localbuzz.app.feature.account.subscription.AccountSubscriptionRoute

/**
 * Full Account/Settings/Privacy graph (Chunk J) — replaces the previous
 * minimal `accountScreen()`. [onSignedOut] must still come from the *root*
 * NavHostController (see `MainNavigation.kt`), not [navController] — this
 * graph's own controller is nested inside the Main graph and has no route
 * back to Splash (Chunk 4 constraint, unchanged). [onOpenSaved]/[onOpenTrips]/
 * [onOpenBusinesses] hand off to other features' existing routes;
 * [onOpenSubscription] hands off to the real RevenueCat paywall
 * (`feature/subscription`, a different chunk's ownership) for purchase/
 * upgrade actions — this graph's own `account/subscription` screen only
 * *displays* status and never touches the RevenueCat SDK's purchase flow
 * directly (chunk spec: "do not duplicate RevenueCat SDK logic").
 * [onOpenNotificationSettings] hands off to the *already-built*
 * `feature/notifications/NotificationsSettingsRoute` screen — a different
 * chunk's ownership (`feature/notifications/` is explicitly excluded from
 * this chunk's file list) that already implements the 9
 * [com.localbuzz.app.domain.model.NotificationPreferences] category toggles
 * plus OS permission-state handling. This graph deliberately does **not**
 * register its own `account/notifications` route — discovered mid-build
 * that one already exists; see `FEATURE_STATUS.md`.
 *
 * **Integration note**: not yet called from `MainScreen.kt` (root
 * navigation, out of this chunk's ownership) — see
 * `feature/account/INTEGRATION_REQUIREMENTS.md` for the exact one-line
 * registration this graph needs, replacing the old `accountScreen(...)` call.
 */
fun NavGraphBuilder.accountGraph(
    navController: NavHostController,
    onOpenSaved: () -> Unit,
    onOpenTrips: () -> Unit,
    onOpenBusinesses: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<MainRoutes.Account> {
        AccountRoute(
            onNavigateToSavedItems = onOpenSaved,
            onNavigateToMyTrips = onOpenTrips,
            onNavigateToMyBusinesses = onOpenBusinesses,
            onNavigateToEditProfile = { navController.navigate(AccountRoutes.EditProfile) },
            onNavigateToLocation = { navController.navigate(AccountRoutes.Location) },
            onNavigateToInterests = { navController.navigate(AccountRoutes.Interests) },
            onNavigateToNotifications = onOpenNotificationSettings,
            onNavigateToSubscription = { navController.navigate(AccountRoutes.SubscriptionStatus) },
            onNavigateToBlockedUsers = { navController.navigate(AccountRoutes.BlockedUsers) },
            onNavigateToPrivacy = { navController.navigate(AccountRoutes.Privacy) },
            onNavigateToHelp = { navController.navigate(AccountRoutes.Help) },
            onNavigateToFeedback = { navController.navigate(AccountRoutes.Feedback) },
            onNavigateToAbout = { navController.navigate(AccountRoutes.About) },
            onNavigateToDataExport = { navController.navigate(AccountRoutes.DataExport) },
            onNavigateToDeleteAccount = { navController.navigate(AccountRoutes.DeleteAccount) },
            onNavigateToDebugInfo = { navController.navigate(com.localbuzz.app.core.navigation.DebugInfoRoute) },
            onSignedOut = onSignedOut,
        )
    }
    composable<AccountRoutes.EditProfile> {
        EditProfileRoute(onNavigateBack = navController::popBackStack)
    }
    composable<AccountRoutes.Location> {
        LocationSettingsRoute(onNavigateBack = navController::popBackStack)
    }
    composable<AccountRoutes.Interests> {
        InterestsRoute(onNavigateBack = navController::popBackStack)
    }
    composable<AccountRoutes.SubscriptionStatus> {
        AccountSubscriptionRoute(
            onNavigateBack = navController::popBackStack,
            onUpgrade = onOpenSubscription,
        )
    }
    composable<AccountRoutes.BlockedUsers> {
        BlockedUsersRoute(onNavigateBack = navController::popBackStack)
    }
    composable<AccountRoutes.Privacy> {
        PrivacyRoute(
            onNavigateBack = navController::popBackStack,
            onNavigateToGuidelines = { navController.navigate(com.localbuzz.app.core.navigation.BuzzRoutes.Guidelines) },
        )
    }
    composable<AccountRoutes.Help> {
        HelpRoute(
            onNavigateBack = navController::popBackStack,
            onNavigateToFeedback = { navController.navigate(AccountRoutes.Feedback) },
        )
    }
    composable<AccountRoutes.Feedback> {
        FeedbackRoute(onNavigateBack = navController::popBackStack)
    }
    composable<AccountRoutes.About> {
        AboutRoute(
            onNavigateBack = navController::popBackStack,
            onNavigateToPrivacy = { navController.navigate(AccountRoutes.Privacy) },
        )
    }
    composable<AccountRoutes.DataExport> {
        DataExportRoute(onNavigateBack = navController::popBackStack)
    }
    composable<AccountRoutes.DeleteAccount> {
        AccountDeletionRoute(
            onNavigateBack = navController::popBackStack,
            onDeletionRequested = onSignedOut,
        )
    }
}
