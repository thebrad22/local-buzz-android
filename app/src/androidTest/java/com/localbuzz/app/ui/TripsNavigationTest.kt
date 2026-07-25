package com.localbuzz.app.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.HiltTestActivity
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.feature.trips.tripsGraph
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/**
 * Same known pre-existing blocker as every other instrumented test in this
 * repo since Chunk 4 (`compileDebugAndroidTestKotlin` fails with
 * `AAPT: error: resource style/Theme.LocalBuzz not found`, see
 * `PROJECT_STATE.md` Known Issues) — written and reviewed, but **not
 * executed** in this environment. Exercises `tripsGraph` directly (this
 * chunk's exposed entry point) with no signed-in user, so every screen
 * resolves to its honest signed-out/empty state rather than needing a live
 * Firestore emulator fixture.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class TripsNavigationTest {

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
                NavHost(navController = navController, startDestination = MainRoutes.Trips) {
                    tripsGraph(navController, onOpenEvent = {})
                }
            }
        }
    }

    @Test
    fun signedOutUserSeesTheSignInPromptOnTripsList() {
        composeRule.onNodeWithText("Sign in to plan a trip").assertExists()
    }

    @Test
    fun tripsTopBarShowsTheTripsTitle() {
        composeRule.onNodeWithText("Trips").assertExists()
    }
}
