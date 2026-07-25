package com.localbuzz.app.feature.buzz

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.BuzzRoutes
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.core.navigation.SubscriptionRoute
import com.localbuzz.app.feature.buzz.guidelines.BuzzGuidelinesScreen
import com.localbuzz.app.feature.buzz.report.BuzzReportScreen
import com.localbuzz.app.feature.buzz.thread.BuzzThreadRoute

/**
 * Registers Buzz's screens on `MainScreen`'s single flat NavHost, matching
 * `homeScreen()`'s pattern — Buzz has no channel picker or subscription
 * route of its own (BUZZ.md §8a), so only three sub-destinations beyond
 * `MainRoutes.Buzz` itself are added here.
 */
fun NavGraphBuilder.buzzScreen(navController: NavHostController) {
    composable<MainRoutes.Buzz> {
        BuzzRoute(
            onNavigateToSubscription = { navController.navigate(SubscriptionRoute) },
            onOpenThread = { channelId, messageId -> navController.navigate(BuzzRoutes.Thread(channelId, messageId)) },
            onOpenReport = { channelId, messageId -> navController.navigate(BuzzRoutes.Report(channelId, messageId)) },
            onOpenGuidelines = { navController.navigate(BuzzRoutes.Guidelines) },
        )
    }

    composable<BuzzRoutes.Thread> {
        BuzzThreadRoute(onNavigateBack = navController::popBackStack)
    }

    composable<BuzzRoutes.Report> {
        BuzzReportScreen(onNavigateBack = navController::popBackStack)
    }

    composable<BuzzRoutes.Guidelines> {
        BuzzGuidelinesScreen(onNavigateBack = navController::popBackStack)
    }
}
