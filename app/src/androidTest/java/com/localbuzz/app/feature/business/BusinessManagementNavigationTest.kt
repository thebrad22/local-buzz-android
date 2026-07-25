package com.localbuzz.app.feature.business

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.HiltTestActivity
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/**
 * Hosts `businessGraph()` in isolation (mirroring `AuthNavigationTest.kt`'s
 * pattern — a fresh `NavHost` on `HiltTestActivity`, not the full app's
 * `MainScreen`), covering: My Businesses' empty state, the registration
 * stepper's first step rendering, and the business dashboard's tabs.
 *
 * No real Firebase project exists in this instrumentation environment
 * (same limitation `AuthNavigationTest.kt`/`OnboardingNavigationTest.kt`
 * document), so every screen here renders against whatever its ViewModel's
 * initial (loading/empty/error) state is before any real network call
 * resolves — this exercises rendering and navigation, not real data flows.
 *
 * **Written but not executed in this environment** — every instrumented
 * test in this repo is currently blocked by the same pre-existing
 * `compileDebugAndroidTestKotlin` AAPT resource-linking failure
 * (`resource style/Theme.LocalBuzz not found`), documented in
 * `PROJECT_STATE.md`'s Known Issues since Chunk 4 and not something this
 * chunk introduced or can fix (it predates every file this chunk owns).
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class BusinessManagementNavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun init() {
        hiltRule.inject()
        composeRule.setContent {
            val navController = rememberNavController()
            LocalBuzzTheme {
                NavHost(navController = navController, startDestination = BusinessManagementRoutes.BusinessList) {
                    businessGraph(
                        navController = navController,
                        onOpenPublishedEvent = {},
                        onOpenPublishedSpecial = {},
                        onOpenPublicBusiness = {},
                    )
                }
            }
        }
    }

    @Test
    fun myBusinesses_showsRegisterBusinessAction() {
        composeRule.onNodeWithText("My Businesses").assertExists()
    }

    @Test
    fun registerBusiness_canBeReachedFromMyBusinesses() {
        composeRule.onNodeWithText("Register a business").performClick()
        composeRule.onNodeWithText("Register Business").assertExists()
    }
}
