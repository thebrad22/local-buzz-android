package com.localbuzz.app.feature.trips

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.feature.trips.component.TripCard

@Composable
fun TripsRoute(
    onCreateTrip: () -> Unit,
    onOpenTrip: (String) -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TripsScreen(uiState = uiState, onAction = viewModel::onAction, onCreateTrip = onCreateTrip, onOpenTrip = onOpenTrip)
}

@Composable
private fun TripsScreen(
    uiState: TripsUiState,
    onAction: (TripsUiAction) -> Unit,
    onCreateTrip: () -> Unit,
    onOpenTrip: (String) -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Trips") },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateTrip) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = "Create trip")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (uiState.isOffline && uiState.currentTabTrips.isNotEmpty()) {
                OfflineBanner(message = "You're offline — showing saved trips")
            }
            PrimaryTabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
                TripsTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { onAction(TripsUiAction.TabSelected(tab)) },
                        text = { Text(tab.label) },
                    )
                }
            }
            when {
                uiState.isSignedOut -> EmptyState(
                    title = "Sign in to plan a trip",
                    description = "Your trips and itineraries are tied to your LocalBuzz account.",
                    icon = Icons.Filled.Luggage,
                    modifier = Modifier.padding(top = 32.dp),
                )
                uiState.isLoading && uiState.currentTabTrips.isEmpty() -> LoadingScreen(message = "Loading your trips…")
                uiState.error != null && uiState.currentTabTrips.isEmpty() -> ErrorState(
                    message = "We couldn't load your trips right now.",
                    onRetry = { onAction(TripsUiAction.Retry) },
                    modifier = Modifier.padding(top = 32.dp),
                )
                uiState.currentTabTrips.isEmpty() -> EmptyState(
                    title = emptyTitle(uiState.selectedTab),
                    description = "Plan a trip to build a day-by-day itinerary of nearby events and specials.",
                    icon = Icons.Filled.Luggage,
                    primaryActionLabel = if (uiState.selectedTab == TripsTab.UPCOMING) "Create a trip" else null,
                    onPrimaryAction = if (uiState.selectedTab == TripsTab.UPCOMING) onCreateTrip else null,
                    modifier = Modifier.padding(top = 32.dp),
                )
                else -> LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(LocalBuzzDimens.space16),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(LocalBuzzDimens.space12),
                ) {
                    items(items = uiState.currentTabTrips, key = { it.trip.id }) { card ->
                        TripCard(model = card, onClick = { onOpenTrip(card.trip.id) })
                    }
                }
            }
        }
    }
}

private fun emptyTitle(tab: TripsTab): String = when (tab) {
    TripsTab.UPCOMING -> "No upcoming trips yet"
    TripsTab.PAST -> "No past trips yet"
    TripsTab.ARCHIVED -> "No archived trips"
}

@Preview(showBackground = true)
@Composable
private fun TripsScreenPreview() {
    LocalBuzzTheme {
        TripsScreen(uiState = TripsUiState(isLoading = false), onAction = {}, onCreateTrip = {}, onOpenTrip = {})
    }
}
