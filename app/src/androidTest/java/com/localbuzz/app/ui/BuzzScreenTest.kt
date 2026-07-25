package com.localbuzz.app.ui

import androidx.compose.ui.test.assertCountEquals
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

/**
 * Buzz instrumented tests (Chunk C, the chunk brief's Compose test list:
 * subscription gate / channel header / message list / composer / reply
 * preview / reactions / edit / delete / report / block / offline / slow
 * mode / moderation message).
 *
 * Written and ready to run; **not executed** in this environment for the
 * same pre-existing `compileDebugAndroidTestKotlin` AAPT resource-linking
 * failure documented in `PROJECT_STATE.md`'s "Known issues" and
 * `HomeScreenTest.kt`'s doc comment — blocks every instrumented test file
 * in this repo, not just this one.
 *
 * This environment has no Firebase-emulator-connected instrumented-test
 * harness with a seeded, signed-in Pro test account and a real
 * `buzzChannels` document, so assertions here deliberately only cover what
 * renders from chrome/state reachable without that: navigating to the
 * Buzz tab and observing the entitlement/loading/gate states real
 * `EntitlementRepository`/`BuzzViewModel` wiring actually produces for an
 * unauthenticated or non-Pro debug session (this repo's default debug
 * app-start state, matching `BottomNavigationTest`'s convention). A real
 * signed-in-Pro-with-a-channel walkthrough (message send/edit/react/
 * report/block/offline) needs the Firebase Emulator Suite wired into the
 * instrumented-test harness — flagged as a required follow-up in
 * `feature/buzz/INTEGRATION_REQUIREMENTS.md`, not something this chunk's
 * test file can fake its way around.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class BuzzScreenTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun init() {
        hiltRule.inject()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("LocalBuzz").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Buzz").performClick()
    }

    @Test
    fun buzzTabNavigatesAwayFromHome() {
        composeRule.onAllNodesWithText("Recommended near you").assertCountEquals(0)
    }

    @Test
    fun subscriptionGateRendersProBrandingWhenNotEntitled() {
        // The Chunk 1 no-op EntitlementRepository always reports non-Pro (never a release Pro
        // bypass — see core.billing.NoOpEntitlementRepository) — so an unconfigured debug build
        // deterministically lands on the subscription gate, never fabricated channel content.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("LocalBuzz Pro").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Join the conversation with LocalBuzz Pro").assertExists()
    }

    @Test
    fun subscriptionGateExposesViewProPlansAndRestoreAccess() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("View Pro Plans").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View Pro Plans").assertExists()
        composeRule.onNodeWithText("Restore access").assertExists()
    }

    @Test
    fun viewProPlansNavigatesToTheSubscriptionScreen() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("View Pro Plans").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View Pro Plans").performClick()
        // SubscriptionRoute is a pre-existing, out-of-scope destination for this chunk — this
        // only asserts navigation left the gate, not what that screen itself renders.
        composeRule.onAllNodesWithText("Join the conversation with LocalBuzz Pro").assertCountEquals(0)
    }
}
