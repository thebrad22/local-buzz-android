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

@HiltAndroidTest
@RunWith(JUnit4::class)
class AccountNavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun init() {
        hiltRule.inject()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Account").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Account").performClick()
    }

    @Test
    fun myBusinessesRowNavigatesToMyBusinesses() {
        composeRule.onNodeWithText("My businesses").performClick()
        composeRule.onNodeWithText("You don't manage any businesses yet").assertExists()
    }

    @Test
    fun subscriptionRowNavigatesToSubscription() {
        composeRule.onNodeWithText("Subscription").performClick()
        composeRule.onNodeWithText("LocalBuzz Pro").assertExists()
    }
}
