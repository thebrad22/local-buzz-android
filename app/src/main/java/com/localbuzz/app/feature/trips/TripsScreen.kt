package com.localbuzz.app.feature.trips

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme

@Composable
fun TripsRoute(
    onCreateTrip: () -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TripsScreen(uiState = uiState, onAction = viewModel::onAction, onCreateTrip = onCreateTrip)
}

@Composable
private fun TripsScreen(
    uiState: TripsUiState,
    onAction: (TripsUiAction) -> Unit,
    onCreateTrip: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Trips") },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateTrip) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = "Create trip")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
                TripsTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { onAction(TripsUiAction.TabSelected(tab)) },
                        text = { Text(tab.label) },
                    )
                }
            }
            EmptyState(
                title = if (uiState.selectedTab == TripsTab.UPCOMING) "No upcoming trips yet" else "No past trips yet",
                description = "Plan a trip to build a day-by-day itinerary of nearby events and " +
                    "specials. Real itinerary planning arrives in the trip planner phase.",
                icon = Icons.Filled.Luggage,
                primaryActionLabel = "Create a trip",
                onPrimaryAction = onCreateTrip,
                modifier = Modifier.padding(top = 32.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TripsScreenPreview() {
    LocalBuzzTheme {
        TripsScreen(uiState = TripsUiState(), onAction = {}, onCreateTrip = {})
    }
}
