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

/** Location is the only mandatory onboarding step (PROJECT_STATE.md decision
 * #9) — Continue stays disabled there until a location is entered, and every
 * other step can proceed immediately. */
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
    fun continueMovesFromNamePhotoToLocation() {
        composeRule.onNodeWithText("What should we call you?").assertExists()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Where are you exploring from?").assertExists()
    }

    @Test
    fun continueIsDisabledOnLocationUntilFilledIn() {
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Continue").assertIsNotEnabled()

        composeRule.onNodeWithText("City or ZIP code").performTextInput("Austin, TX")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("How far should we look?").assertExists()
    }

    @Test
    fun backReturnsToThePreviousStep() {
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Where are you exploring from?").assertExists()

        composeRule.onNodeWithText("Back").performClick()
        composeRule.onNodeWithText("What should we call you?").assertExists()
    }
}
