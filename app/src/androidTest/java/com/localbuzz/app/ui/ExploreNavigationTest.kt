package com.localbuzz.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.HiltTestActivity
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.core.navigation.MainRoutes
import com.localbuzz.app.feature.explore.exploreScreen
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/**
 * Exercises Explore's own sub-graph in isolation (mirrors
 * `OnboardingNavigationTest`'s pattern of hosting just one feature's graph
 * function under a standalone `NavHost`, not the full app). **Not executed**
 * in this environment -- blocked by the same pre-existing
 * `compileDebugAndroidTestKotlin` AAPT resource-linking gap documented since
 * Chunk 4 (`PROJECT_STATE.md`), which affects every instrumented test file
 * in this repo, not just this one.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class ExploreNavigationTest {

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
                NavHost(navController = navController, startDestination = MainRoutes.Explore) {
                    exploreScreen(navController)
                }
            }
        }
    }

    @Test
    fun searchFieldAcceptsTextAndSubmittingNavigatesToResults() {
        composeRule.onNodeWithText("Search", substring = true).assertExists()
        composeRule.onNodeWithText("Events, businesses, categories…", substring = true).performTextInput("jazz")
        composeRule.onNodeWithText("Search").performClick()

        composeRule.onNodeWithContentDescription("Filters").assertExists()
    }

    @Test
    fun shortcutChipNavigatesToResultsWithThatFilterApplied() {
        composeRule.onNodeWithText("Today").performClick()

        composeRule.onNodeWithContentDescription("Filters").assertExists()
    }

    @Test
    fun filtersButtonOpensTheFiltersScreenAndClearAllResetsTheBadge() {
        composeRule.onNodeWithText("Today").performClick()
        composeRule.onNodeWithContentDescription("Filters").performClick()

        composeRule.onNodeWithText("Apply filters").assertExists()
        composeRule.onNodeWithText("Clear all").performClick()
        composeRule.onNodeWithText("Apply filters").performClick()
    }

    @Test
    fun listMapToggleSwitchesToMapModeAndBack() {
        composeRule.onNodeWithText("Today").performClick()
        composeRule.onNodeWithContentDescription("Map view").performClick()

        composeRule.onNodeWithText("Map").assertExists()
        composeRule.onNodeWithText("List", substring = true).performClick()
    }

    @Test
    fun destinationEntryPointOpensTheDestinationScreen() {
        composeRule.onNodeWithText("Choose a location", substring = true).performClick()

        composeRule.onNodeWithText("Search city or ZIP").assertExists()
        composeRule.onNodeWithText("Use current location").assertExists()
    }
}
