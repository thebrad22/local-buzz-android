package com.localbuzz.app.feature.details.report

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.core.navigation.ReportRoute

fun NavGraphBuilder.reportScreen(navController: NavHostController) {
    composable<ReportRoute> {
        ReportScreen(onNavigateBack = navController::popBackStack)
    }
}
