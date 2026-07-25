package com.localbuzz.app.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
 * Home discovery-feed instrumented tests (Chunk 5, `APP_SPEC.md`'s Compose
 * test list). Assumes the debug default app-start destination is Main and
 * lands on the Home tab, matching [BottomNavigationTest]'s convention.
 *
 * Written and ready to run; **not executed** in this environment for the
 * same pre-existing reason recorded in `PROJECT_STATE.md`'s "Known issues"
 * (`compileDebugAndroidTestKotlin`'s AAPT resource-linking failure predates
 * this chunk and blocks every instrumented test file, not just this one).
 * Assertions here deliberately only depend on chrome that renders
 * regardless of whether any Firestore content exists yet (top bar, chip
 * row, empty/no-location state), since this environment has no
 * emulator-connected instrumented-test harness to seed real feed content
 * through.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class HomeScreenTest {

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
    }

    @Test
    fun homeTopBarRendersTheWordmark() {
        composeRule.onNodeWithText("LocalBuzz").assertExists()
    }

    @Test
    fun notificationIconIsPresentAndClickable() {
        composeRule.onNodeWithContentDescription("Notifications").assertExists().performClick()
    }

    @Test
    fun tappingTheLocationLabelOpensTheLocationSelector() {
        composeRule.onNodeWithText("LocalBuzz").performClick()
        composeRule.onNodeWithText("Your location").assertExists()
    }

    @Test
    fun categoryChipRowShowsEveryChip() {
        listOf("All", "Events", "Specials", "Food", "Music", "Family", "Sports", "Outdoors", "Community").forEach { label ->
            composeRule.onNodeWithText(label).assertExists()
        }
    }

    @Test
    fun selectingACategoryChipMarksItSelected() {
        composeRule.onNodeWithText("Food").performClick()
        composeRule.onNodeWithText("Food").assertIsSelected()
    }

    @Test
    fun sectionHeadersRenderForEveryFeedSection() {
        listOf("Recommended near you", "Happening today", "This weekend", "Nearby specials", "New local businesses")
            .forEach { title -> composeRule.onNodeWithText(title).assertExists() }
    }
}
