package com.localbuzz.app.feature.trips.addevent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.SectionHeader
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.InterestCategory
import com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryStatus
import java.time.format.DateTimeFormatter

@Composable
fun AddLocalBuzzEventRoute(
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    viewModel: AddEventViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AddEventScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack, onOpenEvent = onOpenEvent)
}

@Composable
private fun AddEventScreen(
    uiState: AddEventUiState,
    onAction: (AddEventUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(AddEventUiAction.TransientMessageShown)
        }
    }

    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Find Events", onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding), message = "Loading events…")
            uiState.error != null -> ErrorState(message = "We couldn't load events.", onRetry = { onAction(AddEventUiAction.Retry) }, modifier = Modifier.padding(padding))
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                item { TripScopeCard(uiState) }
                uiState.discoveryResult?.let { discovery ->
                    item { DiscoveryStatusCard(discovery) }
                }
                if (uiState.savedEvents.isEmpty() && uiState.nearbyEvents.isEmpty()) {
                    item {
                        EmptyState(
                            title = if (uiState.destinationConfigured) "No LocalBuzz events found" else "Add a destination to discover events",
                            description = if (uiState.destinationConfigured) {
                                "We couldn't find published events near this trip's destination."
                            } else {
                                "Set a destination with a resolved location on this trip to see nearby events."
                            },
                            icon = LocalBuzzIcons.EmptyInbox,
                            modifier = Modifier.padding(top = LocalBuzzDimens.space16),
                        )
                    }
                }
                if (uiState.savedEvents.isNotEmpty()) {
                    item { SectionHeader(title = "Your saved events", modifier = Modifier.padding(vertical = LocalBuzzDimens.space8)) }
                    items(items = uiState.savedEvents, key = { "saved_${it.id}" }) { event ->
                        EventRow(event, uiState.addedEventIds.contains(event.id), uiState.addingEventId == event.id, onOpenEvent) {
                            onAction(AddEventUiAction.AddEvent(event))
                        }
                    }
                }
                if (uiState.nearbyEvents.isNotEmpty()) {
                    item { SectionHeader(title = "Near your destination", modifier = Modifier.padding(vertical = LocalBuzzDimens.space8)) }
                    items(items = uiState.nearbyEvents, key = { "nearby_${it.id}" }) { event ->
                        EventRow(event, uiState.addedEventIds.contains(event.id), uiState.addingEventId == event.id, onOpenEvent) {
                            onAction(AddEventUiAction.AddEvent(event))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripScopeCard(uiState: AddEventUiState) {
    Card(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space4)) {
            Text(text = uiState.destinationLabel ?: "No destination set", style = MaterialTheme.typography.titleMedium)
            if (uiState.tripStartDate != null && uiState.tripEndDate != null) {
                Text(
                    text = "${uiState.tripStartDate.format(DateTimeFormatter.ofPattern("MMM d"))} – ${uiState.tripEndDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (uiState.tripInterests.isNotEmpty()) {
                Text(
                    text = "Interests: " + uiState.tripInterests.mapNotNull { InterestCategory.fromId(it)?.displayName }.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DiscoveryStatusCard(discovery: com.localbuzz.app.domain.usecase.trips.ExternalEventDiscoveryResult) {
    if (discovery.status == ExternalEventDiscoveryStatus.OK) return
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4)) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = "Beyond LocalBuzz", style = MaterialTheme.typography.titleSmall)
            Text(
                text = discovery.message ?: "External event search isn't available right now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EventRow(event: Event, isAdded: Boolean, isAdding: Boolean, onOpenEvent: (String) -> Unit, onAdd: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4)
            .clickable { onOpenEvent(event.id) },
    ) {
        Row(modifier = Modifier.padding(LocalBuzzDimens.space16), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = event.title, style = MaterialTheme.typography.titleMedium)
                if (!event.venueName.isNullOrBlank()) {
                    Text(text = event.venueName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = onAdd, enabled = !isAdded && !isAdding) {
                Text(if (isAdded) "Added" else if (isAdding) "Adding…" else "Add to trip")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AddEventScreenPreview() {
    LocalBuzzTheme {
        AddEventScreen(uiState = AddEventUiState(isLoading = false, destinationConfigured = true), onAction = {}, onNavigateBack = {}, onOpenEvent = {})
    }
}
