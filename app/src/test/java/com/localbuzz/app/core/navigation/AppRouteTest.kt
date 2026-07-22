package com.localbuzz.app.core.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Guards against accidental route collisions — every screen must be
 * reachable through a distinct typed route (see AppRoutes.kt doc comment). */
class AppRouteTest {

    @Test
    fun `top level and auth and onboarding graph routes are all distinct`() {
        val routes: List<AppRoute> = listOf(
            SplashRoute,
            AuthRoutes.Graph,
            AuthRoutes.Welcome,
            AuthRoutes.SignIn,
            AuthRoutes.CreateAccount,
            AuthRoutes.VerifyEmail,
            AuthRoutes.ResetPassword,
            OnboardingRoutes.Graph,
            OnboardingRoutes.NamePhoto,
            OnboardingRoutes.Location,
            OnboardingRoutes.SearchRadius,
            OnboardingRoutes.Interests,
            OnboardingRoutes.OptionalDetails,
            OnboardingRoutes.Notifications,
            OnboardingRoutes.Completion,
            MainRoutes.Graph,
            MainRoutes.Home,
            MainRoutes.Explore,
            MainRoutes.Buzz,
            MainRoutes.Trips,
            MainRoutes.Account,
            BusinessRoutes.MyBusinesses,
            BusinessRoutes.Register,
            BusinessRoutes.CreateEvent,
            BusinessRoutes.CreateSpecial,
            SubscriptionRoute,
            SavedItemsRoute,
            CreateTripRoute,
            DebugInfoRoute,
        )
        assertThat(routes.toSet()).hasSize(routes.size)
    }

    @Test
    fun `business dashboard route carries its business id`() {
        val route = BusinessRoutes.Dashboard(businessId = "biz-123")
        assertThat(route.businessId).isEqualTo("biz-123")
    }
}
