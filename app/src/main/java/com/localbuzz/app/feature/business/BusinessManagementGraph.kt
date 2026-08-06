package com.localbuzz.app.feature.business

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.localbuzz.app.feature.business.analytics.BusinessAnalyticsScreen
import com.localbuzz.app.feature.business.dashboard.BusinessDashboardScreen
import com.localbuzz.app.feature.business.edit.EditBusinessScreen
import com.localbuzz.app.feature.business.events.EventEditorScreen
import com.localbuzz.app.feature.business.list.MyBusinessesScreen
import com.localbuzz.app.feature.business.register.RegisterBusinessScreen
import com.localbuzz.app.feature.business.specials.SpecialEditorScreen
import com.localbuzz.app.feature.business.verification.BusinessVerificationScreen

/**
 * The complete business-management navigation graph — registers every route
 * in `BusinessManagementRoutes`. **Not wired into `MainScreen.kt`'s root
 * `NavHost`** (per this chunk's instructions) — see
 * `feature/business/INTEGRATION_REQUIREMENTS.md` for the exact one-line
 * change (and Account → My Businesses retargeting) needed to reach this
 * graph from the rest of the app instead of the old Chunk-1 placeholder
 * `businessScreens()` graph, which is left untouched for compile
 * compatibility in the meantime.
 */
fun NavGraphBuilder.businessGraph(
    navController: NavHostController,
    onOpenPublishedEvent: (String) -> Unit,
    onOpenPublishedSpecial: (String) -> Unit,
    onOpenPublicBusiness: (String) -> Unit,
) {
    composable<BusinessManagementRoutes.BusinessList> {
        MyBusinessesScreen(
            onNavigateBack = { navController.popBackStack() },
            onRegisterBusiness = { navController.navigate(BusinessManagementRoutes.RegisterBusiness()) },
            onManageBusiness = { businessId -> navController.navigate(BusinessManagementRoutes.BusinessDashboard(businessId)) },
        )
    }

    // A "Claim this business" CTA (`BusinessCard`'s `onClaim`, business
    // detail screen's `onClaimBusiness`) is meant to reach this same route
    // with `prefillBusinessId` set -- see `BUSINESS_DISCOVERY.md` §10 for
    // why wiring those CTA callbacks to actually navigate here is a
    // documented follow-up rather than fully built out this chunk (this
    // graph isn't wired into `MainScreen.kt`'s root `NavHost` yet at all,
    // independent of this feature -- see this file's own top doc comment).
    composable<BusinessManagementRoutes.RegisterBusiness> { entry ->
        val route = entry.toRoute<BusinessManagementRoutes.RegisterBusiness>()
        RegisterBusinessScreen(
            onNavigateBack = { navController.popBackStack() },
            onFinished = { businessId ->
                navController.navigate(BusinessManagementRoutes.BusinessDashboard(businessId)) {
                    popUpTo(BusinessManagementRoutes.RegisterBusiness(route.prefillBusinessId)) { inclusive = true }
                }
            },
        )
    }

    composable<BusinessManagementRoutes.BusinessDashboard> {
        BusinessDashboardScreen(
            onNavigateBack = { navController.popBackStack() },
            onEditBusiness = { businessId -> navController.navigate(BusinessManagementRoutes.EditBusiness(businessId)) },
            onVerification = { businessId -> navController.navigate(BusinessManagementRoutes.BusinessVerification(businessId)) },
            onAnalytics = { businessId -> navController.navigate(BusinessManagementRoutes.BusinessAnalytics(businessId)) },
            onCreateEvent = { businessId -> navController.navigate(BusinessManagementRoutes.CreateEvent(businessId)) },
            onEditEvent = { businessId, eventId -> navController.navigate(BusinessManagementRoutes.EditEvent(businessId, eventId)) },
            onCreateSpecial = { businessId -> navController.navigate(BusinessManagementRoutes.CreateSpecial(businessId)) },
            onEditSpecial = { businessId, specialId -> navController.navigate(BusinessManagementRoutes.EditSpecial(businessId, specialId)) },
            onOpenPublishedEvent = onOpenPublishedEvent,
            onOpenPublishedSpecial = onOpenPublishedSpecial,
            onOpenPublicBusiness = onOpenPublicBusiness,
        )
    }

    composable<BusinessManagementRoutes.EditBusiness> {
        EditBusinessScreen(onNavigateBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
    }

    composable<BusinessManagementRoutes.BusinessVerification> {
        BusinessVerificationScreen(onNavigateBack = { navController.popBackStack() }, onSubmitted = { navController.popBackStack() })
    }

    composable<BusinessManagementRoutes.CreateEvent> {
        EventEditorScreen(
            onNavigateBack = { navController.popBackStack() },
            onDeleted = { navController.popBackStack() },
            onDuplicated = { newEventId ->
                val businessId = it.arguments?.getString("businessId").orEmpty()
                navController.navigate(BusinessManagementRoutes.EditEvent(businessId, newEventId)) {
                    popUpTo(BusinessManagementRoutes.CreateEvent(businessId)) { inclusive = true }
                }
            },
        )
    }

    composable<BusinessManagementRoutes.EditEvent> { backStackEntry ->
        EventEditorScreen(
            onNavigateBack = { navController.popBackStack() },
            onDeleted = { navController.popBackStack() },
            onDuplicated = { newEventId ->
                val businessId = backStackEntry.arguments?.getString("businessId").orEmpty()
                navController.navigate(BusinessManagementRoutes.EditEvent(businessId, newEventId)) {
                    popUpTo(BusinessManagementRoutes.BusinessDashboard(businessId))
                }
            },
        )
    }

    composable<BusinessManagementRoutes.CreateSpecial> {
        SpecialEditorScreen(
            onNavigateBack = { navController.popBackStack() },
            onDeleted = { navController.popBackStack() },
            onDuplicated = { newSpecialId ->
                val businessId = it.arguments?.getString("businessId").orEmpty()
                navController.navigate(BusinessManagementRoutes.EditSpecial(businessId, newSpecialId)) {
                    popUpTo(BusinessManagementRoutes.CreateSpecial(businessId)) { inclusive = true }
                }
            },
        )
    }

    composable<BusinessManagementRoutes.EditSpecial> { backStackEntry ->
        SpecialEditorScreen(
            onNavigateBack = { navController.popBackStack() },
            onDeleted = { navController.popBackStack() },
            onDuplicated = { newSpecialId ->
                val businessId = backStackEntry.arguments?.getString("businessId").orEmpty()
                navController.navigate(BusinessManagementRoutes.EditSpecial(businessId, newSpecialId)) {
                    popUpTo(BusinessManagementRoutes.BusinessDashboard(businessId))
                }
            },
        )
    }

    composable<BusinessManagementRoutes.BusinessAnalytics> {
        BusinessAnalyticsScreen(onNavigateBack = { navController.popBackStack() })
    }
}
