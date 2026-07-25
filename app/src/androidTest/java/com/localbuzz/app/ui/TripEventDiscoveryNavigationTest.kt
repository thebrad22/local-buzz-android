package com.localbuzz.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.HiltTestActivity
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.feature.trips.discovery.TripEventDiscoverySetupRoute
import com.localbuzz.app.feature.trips.discovery.tripEventDiscoveryGraph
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
 * executed** in this environment (confirmed by actually attempting the
 * standard `TripsNavigationTest.kt`/`AuthNavigationTest.kt` precedent's
 * build command, which fails identically). Exercises
 * `tripEventDiscoveryGraph` directly (this chunk's exposed entry point)
 * against a nonexistent trip ID — with no signed-in user and no Firestore
 * emulator fixture, `TripEventDiscoveryViewModel` honestly resolves to its
 * trip-not-found error state, which is exactly what this test asserts.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class TripEventDiscoveryNavigationTest {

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
                NavHost(navController = navController, startDestination = TripEventDiscoverySetupRoute("nonexistent-trip")) {
                    tripEventDiscoveryGraph(navController, onOpenTrip = {})
                }
            }
        }
    }

    @Test
    fun setupScreenShowsAnHonestErrorForATripThatDoesNotExist() {
        composeRule.onNodeWithText("Find Events").assertExists()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("We couldn't load this trip.").assertExists()
    }
}
