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
import com.localbuzz.app.core.navigation.OnboardingRoutes
import com.localbuzz.app.feature.onboarding.onboardingGraph
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/**
 * Name and Location are the two mandatory decision points (APP_SPEC.md):
 * Continue on Name/Photo stays disabled until a display name is entered
 * (no "skip" concept for the name itself, only the photo); Continue on
 * Location stays disabled until a location is resolved one way or another —
 * "Set location later" is used here rather than search/current-location to
 * keep this test deterministic and network-independent.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class OnboardingNavigationTest {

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
                NavHost(navController = navController, startDestination = OnboardingRoutes.Graph) {
                    onboardingGraph(navController)
                }
            }
        }
    }

    @Test
    fun continueIsDisabledOnNamePhotoUntilADisplayNameIsEntered() {
        composeRule.onNodeWithText("What should we call you?").assertExists()
        composeRule.onNodeWithText("Continue").assertIsNotEnabled()

        composeRule.onNodeWithText("Display name").performTextInput("Alex")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Where are you exploring from?").assertExists()
    }

    @Test
    fun continueIsDisabledOnLocationUntilResolved() {
        composeRule.onNodeWithText("Display name").performTextInput("Alex")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Continue").assertIsNotEnabled()

        composeRule.onNodeWithText("Set location later").performClick()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("How far should we look?").assertExists()
    }

    @Test
    fun backReturnsToThePreviousStep() {
        composeRule.onNodeWithText("Display name").performTextInput("Alex")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Where are you exploring from?").assertExists()

        composeRule.onNodeWithText("Back").performClick()
        composeRule.onNodeWithText("What should we call you?").assertExists()
    }
}
