package com.localbuzz.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.localbuzz.app.MainActivity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** Assumes the debug default app-start destination is Main (see
 * local.properties.example / SETUP.md) — the default for a fresh checkout. */
@HiltAndroidTest
@RunWith(JUnit4::class)
class BottomNavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun init() {
        hiltRule.inject()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Explore").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun bottomNavigationShowsAllFiveDestinations() {
        listOf("Home", "Explore", "Buzz", "Trips", "Account").forEach { label ->
            composeRule.onNodeWithText(label).assertExists()
        }
    }

    @Test
    fun selectingExploreShowsExploreScreen() {
        composeRule.onNodeWithText("Explore").performClick()
        composeRule.onNodeWithText("Search data coming soon").assertExists()
    }

    @Test
    fun selectingTripsShowsTripsScreen() {
        composeRule.onNodeWithText("Trips").performClick()
        composeRule.onNodeWithText("No upcoming trips yet").assertExists()
    }
}
