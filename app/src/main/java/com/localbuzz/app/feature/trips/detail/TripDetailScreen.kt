package com.localbuzz.app.feature.trips.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.common.ExternalIntents
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.core.itinerary.DayGrouper
import com.localbuzz.app.core.itinerary.ItineraryCalendarIntent
import com.localbuzz.app.core.itinerary.TripShareTextBuilder
import com.localbuzz.app.domain.model.Trip
import com.localbuzz.app.feature.trips.component.ItineraryItemCard
import java.time.format.DateTimeFormatter

@Composable
fun TripDetailScreenRoute(
    onNavigateBack: () -> Unit,
    onEditTrip: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onFindEvents: (String) -> Unit,
    onOptimize: (String) -> Unit,
    onAddItem: (String) -> Unit,
    onEditItem: (String, String) -> Unit,
    viewModel: TripDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TripDetailScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onEditTrip = { onEditTrip(viewModel.tripId) },
        onOpenMap = { onOpenMap(viewModel.tripId) },
        onFindEvents = { onFindEvents(viewModel.tripId) },
        onOptimize = { onOptimize(viewModel.tripId) },
        onAddItem = { onAddItem(viewModel.tripId) },
        onEditItem = { itemId -> onEditItem(viewModel.tripId, itemId) },
    )
}

@Composable
private fun TripDetailScreen(
    uiState: TripDetailUiState,
    onAction: (TripDetailUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onEditTrip: () -> Unit,
    onOpenMap: () -> Unit,
    onFindEvents: () -> Unit,
    onOptimize: () -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (String) -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            onAction(TripDetailUiAction.TransientMessageShown)
        }
    }

    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = uiState.trip?.name ?: "Trip",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.trip != null) {
                        IconButton(onClick = {
                            val days = uiState.days.map { DayGrouper.Day(it.date, it.items.map { model -> model.item }) }
                            ExternalIntents.launchShare(context, TripShareTextBuilder.buildTripShareText(uiState.trip, days))
                        }) { Icon(imageVector = LocalBuzzIcons.Share, contentDescription = "Share trip") }
                        IconButton(onClick = onOpenMap) { Icon(imageVector = Icons.Filled.Map, contentDescription = "View map") }
                        IconButton(onClick = onEditTrip) { Icon(imageVector = Icons.Filled.Edit, contentDescription = "Edit trip") }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (uiState.trip != null) {
                FloatingActionButton(onClick = onAddItem) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = "Add item")
                }
            }
        },
    ) { padding ->
        when {
            uiState.isLoading && uiState.trip == null -> LoadingScreen(modifier = Modifier.padding(padding), message = "Loading trip…")
            uiState.error != null && uiState.trip == null -> ErrorState(
                message = "We couldn't load this trip.",
                onRetry = { onAction(TripDetailUiAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.trip != null -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (uiState.isOffline) OfflineBanner(message = "You're offline — showing saved trip data")
                TripHeader(uiState.trip, onFindEvents, onOptimize)
                if (!uiState.hasAnyItems) {
                    EmptyState(
                        title = "No items yet",
                        description = "Add LocalBuzz events, or custom items like meals and travel, to build your itinerary.",
                        icon = LocalBuzzIcons.TripsOutlined,
                        primaryActionLabel = "Add an item",
                        onPrimaryAction = onAddItem,
                        modifier = Modifier.padding(top = 32.dp),
                    )
                } else {
                    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = LocalBuzzDimens.space32)) {
                        uiState.days.forEach { day ->
                            item(key = "header_${day.date}") { DaySectionHeader(day) }
                            if (day.items.isEmpty()) {
                                item(key = "empty_${day.date}") {
                                    Text(
                                        text = "Nothing planned yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
                                    )
                                }
                            } else {
                                itemsIndexed(items = day.items, key = { _, model -> model.item.id }) { index, model ->
                                    ItineraryItemCard(
                                        model = model,
                                        onClick = { onEditItem(model.item.id) },
                                        onMoveUp = if (index > 0) { { onAction(TripDetailUiAction.MoveItemUp(model.item.id)) } } else null,
                                        onMoveDown = if (index < day.items.lastIndex) { { onAction(TripDetailUiAction.MoveItemDown(model.item.id)) } } else null,
                                        onDelete = { onAction(TripDetailUiAction.RequestDeleteItem(model.item.id)) },
                                        onAddToCalendar = {
                                            val ok = ItineraryCalendarIntent.launchAddToCalendar(context, model.item, uiState.trip.timezone)
                                            if (!ok) onAction(TripDetailUiAction.AddToCalendar(model.item.id))
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                                    )
                                }
                            }
                        }
                        if (uiState.unscheduledItems.isNotEmpty()) {
                            item(key = "unscheduled_header") { DaySectionHeader(null) }
                            items(items = uiState.unscheduledItems, key = { "unsched_${it.item.id}" }) { model ->
                                ItineraryItemCard(
                                    model = model,
                                    onClick = { onEditItem(model.item.id) },
                                    onMoveUp = null,
                                    onMoveDown = null,
                                    onDelete = { onAction(TripDetailUiAction.RequestDeleteItem(model.item.id)) },
                                    onAddToCalendar = {},
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.pendingDeleteItemId != null) {
        ConfirmationDialog(
            title = "Remove this item?",
            text = "This removes it from your itinerary. This can't be undone.",
            confirmLabel = "Remove",
            isDestructive = true,
            onConfirm = { onAction(TripDetailUiAction.ConfirmDeleteItem) },
            onDismiss = { onAction(TripDetailUiAction.DismissDeleteItem) },
        )
    }
}

@Composable
private fun TripHeader(trip: Trip, onFindEvents: () -> Unit, onOptimize: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(LocalBuzzDimens.space16)) {
        if (!trip.destinationLabel.isNullOrBlank()) {
            Text(text = trip.destinationLabel, style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            text = "${trip.startDate.format(DateTimeFormatter.ofPattern("MMM d"))} – ${trip.endDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(modifier = Modifier.padding(top = LocalBuzzDimens.space8), horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8)) {
            SecondaryButton(text = "Find Events", onClick = onFindEvents, fullWidth = false, icon = Icons.Filled.Search)
            SecondaryButton(text = "Optimize", onClick = onOptimize, fullWidth = false, icon = Icons.Filled.AutoAwesome)
        }
    }
}

@Composable
private fun DaySectionHeader(day: DayUiModel?) {
    val label = if (day == null) {
        "Unscheduled"
    } else {
        day.date.format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
    }
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space8),
    )
}

@Preview(showBackground = true)
@Composable
private fun TripDetailScreenPreview() {
    LocalBuzzTheme {
        TripDetailScreen(
            uiState = TripDetailUiState(isLoading = false),
            onAction = {}, onNavigateBack = {}, onEditTrip = {}, onOpenMap = {},
            onFindEvents = {}, onOptimize = {}, onAddItem = {}, onEditItem = {},
        )
    }
}
