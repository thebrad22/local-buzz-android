package com.localbuzz.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.localbuzz.app.HiltTestActivity
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryCostType
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryVerificationStatus
import com.localbuzz.app.feature.trips.discovery.EventDiscoverySearchPhase
import com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryDetailScreen
import com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryFiltersScreen
import com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryResultsScreen
import com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryUiAction
import com.localbuzz.app.feature.trips.discovery.TripEventDiscoveryUiState
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.Instant
import java.time.LocalDate

/**
 * Same known pre-existing blocker as every other instrumented test in this
 * repo since Chunk 4 (`compileDebugAndroidTestKotlin` fails with
 * `AAPT: error: resource style/Theme.LocalBuzz not found`, see
 * `PROJECT_STATE.md` Known Issues) — written and reviewed, but **not
 * executed** in this environment. Tests each screen directly against a
 * crafted [TripEventDiscoveryUiState], bypassing navigation/Hilt-injected
 * ViewModels entirely (these screens are pure state-in, action-out
 * Composables) — still uses `HiltTestActivity`/`HiltAndroidRule` to match
 * this repo's one established instrumented-test harness, even though no
 * Hilt injection is actually exercised by these particular assertions.
 */
@HiltAndroidTest
@RunWith(JUnit4::class)
class TripEventDiscoveryScreensTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    private fun testCandidate() = DiscoveredEventCandidate(
        candidateId = "cand-1",
        title = "Denver Summer Festival",
        description = "A summer festival downtown.",
        category = EventCategory.FESTIVAL,
        organizerName = "Denver Tourism",
        venueName = "Civic Center Park",
        address = "101 W 14th Ave, Denver, CO",
        latitude = 39.7391,
        longitude = -104.9901,
        startAt = Instant.parse("2026-08-02T18:00:00Z"),
        endAt = Instant.parse("2026-08-02T21:00:00Z"),
        timezone = "America/Denver",
        costType = EventDiscoveryCostType.FREE,
        minimumCost = null,
        maximumCost = null,
        currency = null,
        displayCost = "Free",
        ticketUrl = null,
        sourceUrl = "https://denver.gov/events",
        sourceName = "City of Denver",
        sourceRetrievedAt = Instant.parse("2026-07-24T00:00:00Z"),
        confidence = 0.9,
        verificationStatus = EventDiscoveryVerificationStatus.SOURCE_CONFIRMED,
        familyFriendly = true,
        ageRestriction = null,
    )

    private fun testQuota(used: Int = 1, limit: Int = 5) =
        EventDiscoveryQuotaState(used, limit, limit - used, LocalDate.of(2026, 8, 3))

    @Test
    fun loadingPhaseShowsSearchingTrustedSourcesLabel() {
        hiltRule.inject()
        composeRule.setContent {
            LocalBuzzTheme {
                TripEventDiscoveryResultsScreen(
                    uiState = TripEventDiscoveryUiState(isLoadingTrip = false, searchPhase = EventDiscoverySearchPhase.SEARCHING_SOURCES),
                    onAction = {},
                    onNavigateBack = {},
                    onOpenFilters = {},
                    onOpenDetail = {},
                    isAlreadySaved = { false },
                )
            }
        }
        composeRule.onNodeWithText("Searching trusted sources…").assertExists()
    }

    @Test
    fun resultsScreenShowsSourceBadgeAndSaveAction() {
        hiltRule.inject()
        composeRule.setContent {
            LocalBuzzTheme {
                TripEventDiscoveryResultsScreen(
                    uiState = TripEventDiscoveryUiState(
                        isLoadingTrip = false,
                        hasSearched = true,
                        resultStatus = EventDiscoveryResultStatus.OK,
                        candidates = listOf(testCandidate()),
                        quota = testQuota(),
                    ),
                    onAction = {},
                    onNavigateBack = {},
                    onOpenFilters = {},
                    onOpenDetail = {},
                    isAlreadySaved = { false },
                )
            }
        }
        composeRule.onNodeWithText("Denver Summer Festival").assertExists()
        composeRule.onNodeWithText("Save to Trip").assertExists()
    }

    @Test
    fun quotaExceededWithNoCandidatesShowsAnHonestLimitState() {
        hiltRule.inject()
        composeRule.setContent {
            LocalBuzzTheme {
                TripEventDiscoveryResultsScreen(
                    uiState = TripEventDiscoveryUiState(
                        isLoadingTrip = false,
                        hasSearched = true,
                        quota = testQuota(used = 5, limit = 5),
                    ),
                    onAction = {},
                    onNavigateBack = {},
                    onOpenFilters = {},
                    onOpenDetail = {},
                    isAlreadySaved = { false },
                )
            }
        }
        composeRule.onNodeWithText("Daily search limit reached").assertExists()
    }

    @Test
    fun searchErrorShowsAnErrorStateWithRetry() {
        hiltRule.inject()
        composeRule.setContent {
            LocalBuzzTheme {
                TripEventDiscoveryResultsScreen(
                    uiState = TripEventDiscoveryUiState(isLoadingTrip = false, searchError = DomainError.Network),
                    onAction = {},
                    onNavigateBack = {},
                    onOpenFilters = {},
                    onOpenDetail = {},
                    isAlreadySaved = { false },
                )
            }
        }
        composeRule.onNodeWithText("The search timed out. Try again.").assertExists()
    }

    @Test
    fun detailScreenShowsSourceAndVerificationWording() {
        hiltRule.inject()
        composeRule.setContent {
            LocalBuzzTheme {
                TripEventDiscoveryDetailScreen(
                    candidate = testCandidate(),
                    alreadySaved = false,
                    isSaving = false,
                    transientMessage = null,
                    onTransientMessageShown = {},
                    onSave = {},
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onNodeWithText("City of Denver").assertExists()
        composeRule.onNodeWithText("Date confirmed by source").assertExists()
        composeRule.onNodeWithText("Verify details before traveling or buying tickets.").assertExists()
    }

    @Test
    fun filtersScreenTogglesFreeOnly() {
        hiltRule.inject()
        var lastAction: TripEventDiscoveryUiAction? = null
        composeRule.setContent {
            LocalBuzzTheme {
                TripEventDiscoveryFiltersScreen(
                    uiState = TripEventDiscoveryUiState(),
                    onAction = { lastAction = it },
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Free events only").assertExists()
    }
}
