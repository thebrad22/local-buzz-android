package com.localbuzz.app.feature.notifications

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
 * Hosts `notificationsGraph()` in isolation (mirroring
 * `BusinessManagementNavigationTest.kt`'s pattern — a fresh `NavHost` on
 * `HiltTestActivity`, not the full app's `MainScreen`, since this graph
 * isn't registered there yet — see `INTEGRATION_REQUIREMENTS.md`), covering:
 * the Notification Center's top bar rendering and navigation to Notification
 * Settings via its top-bar action.
 *
 * No real Firebase project exists in this instrumentation environment (same
 * limitation `AuthNavigationTest.kt`/`BusinessManagementNavigationTest.kt`
 * document), so every screen here renders against whatever its ViewModel's
 * initial (loading/signed-out/error) state is before any real network call
 * resolves — this exercises rendering and navigation, not real data flows.
 *
 * **Written but not executed in this environment** — every instrumented
 * test in this repo is currently blocked by the same pre-existing
 * `compileDebugAndroidTestKotlin` AAPT resource-linking failure (`resource
 * style/Theme.LocalBuzz not found`), documented in `PROJECT_STATE.md`'s
 * Known Issues since Chunk 4 and not something this chunk introduced or can
 * fix (it predates every file this chunk owns).
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class NotificationsNavigationTest {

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
                NavHost(navController = navController, startDestination = NotificationsRoute) {
                    notificationsGraph(
                        navController = navController,
                        onOpenEvent = {},
                        onOpenSpecial = {},
                        onOpenBusiness = {},
                        onOpenBuzzThread = { _, _ -> },
                        onOpenTrip = {},
                    )
                }
            }
        }
    }

    @Test
    fun notificationCenter_showsTopBarTitle() {
        composeRule.onNodeWithText("Notifications").assertExists()
    }

    @Test
    fun notificationCenter_settingsAction_opensNotificationSettings() {
        composeRule.onNodeWithContentDescription("Notification settings").performClick()
        composeRule.onNodeWithText("Notification settings").assertExists()
    }
}
