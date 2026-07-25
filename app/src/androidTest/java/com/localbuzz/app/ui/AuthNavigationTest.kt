package com.localbuzz.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.localbuzz.app.HiltTestActivity
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.core.navigation.AuthRoutes
import com.localbuzz.app.feature.auth.authGraph
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/**
 * Exercises the Authentication graph in isolation, without racing
 * MainActivity's app-start resolution (APP_SPEC.md §3.2's required
 * navigation). No real Firebase project exists in this instrumentation
 * environment, so these tests only cover navigation and client-side
 * validation — never a real sign-in/registration outcome, which needs the
 * Auth emulator (see AUTH_SETUP.md's manual emulator test flow instead).
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class AuthNavigationTest {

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
                NavHost(navController = navController, startDestination = AuthRoutes.Graph) {
                    authGraph(navController)
                }
            }
        }
    }

    @Test
    fun welcomeNavigatesToCreateAccountAndBackToSignIn() {
        composeRule.onNodeWithText("Create account").performClick()
        composeRule.onNodeWithText("Already have an account? Sign in").performClick()
        composeRule.onNodeWithText("Forgot password?").assertExists()
    }

    @Test
    fun signInNavigatesToResetPassword() {
        composeRule.onNodeWithText("Sign in").performClick()
        composeRule.onNodeWithText("Forgot password?").performClick()
        composeRule.onNodeWithText("Send reset link").assertExists()
    }

    @Test
    fun welcomeOpensTermsAndPrivacy() {
        composeRule.onNodeWithText("Terms of Service").performClick()
        composeRule.onNodeWithText("Terms of Service", useUnmergedTree = true).assertExists()
    }

    @Test
    fun createAccountShowsPasswordMismatchError() {
        composeRule.onNodeWithText("Create account").performClick()
        composeRule.onNodeWithText("Password").performTextInput("password123")
        composeRule.onNodeWithText("Confirm password").performTextInput("different123")
        composeRule.onNodeWithText("Passwords don't match").assertExists()
    }
}
