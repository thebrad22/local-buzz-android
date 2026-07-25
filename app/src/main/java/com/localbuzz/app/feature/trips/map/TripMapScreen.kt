package com.localbuzz.app.feature.trips.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.TripItem
import java.time.format.DateTimeFormatter

@Composable
fun TripMapScreenRoute(
    onNavigateBack: () -> Unit,
    viewModel: TripMapViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TripMapScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun TripMapScreen(
    uiState: TripMapUiState,
    onAction: (TripMapUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val mapsConfigured = remember { MapsAvailability.isConfigured(context) }

    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = "Trip map",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (mapsConfigured) {
                        IconButton(onClick = { onAction(TripMapUiAction.ToggleListView) }) {
                            Icon(imageVector = if (uiState.showList) Icons.Filled.Map else Icons.AutoMirrored.Filled.List, contentDescription = "Toggle list view")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding), message = "Loading map…")
            uiState.error != null -> ErrorState(message = "We couldn't load this trip's map.", onRetry = { onAction(TripMapUiAction.Retry) }, modifier = Modifier.padding(padding))
            else -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                DayFilterRow(uiState.availableDays, uiState.selectedDay, onAction)
                when {
                    !mapsConfigured -> MapSetupRequired()
                    uiState.markers.isEmpty() && !uiState.showList -> EmptyState(
                        title = "No locations to show",
                        description = "Items on this day don't have coordinates yet.",
                        icon = LocalBuzzIcons.Distance,
                    )
                    uiState.showList -> ItemListFallback(uiState.itemsForSelectedScope)
                    else -> Box(modifier = Modifier.fillMaxSize()) {
                        TripGoogleMap(uiState, onAction)
                        uiState.selectedItem?.let { item ->
                            SelectedItemCard(item, modifier = Modifier.align(Alignment.BottomCenter).padding(LocalBuzzDimens.space16))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayFilterRow(days: List<java.time.LocalDate>, selected: java.time.LocalDate?, onAction: (TripMapUiAction) -> Unit) {
    if (days.isEmpty()) return
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = LocalBuzzDimens.space16),
        horizontalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        modifier = Modifier.padding(vertical = LocalBuzzDimens.space8),
    ) {
        item { FilterChip(selected = selected == null, onClick = { onAction(TripMapUiAction.DaySelected(null)) }, label = { Text("All days") }) }
        items(days) { day ->
            FilterChip(
                selected = selected == day,
                onClick = { onAction(TripMapUiAction.DaySelected(day)) },
                label = { Text(day.format(DateTimeFormatter.ofPattern("MMM d"))) },
            )
        }
    }
}

@Composable
private fun TripGoogleMap(uiState: TripMapUiState, onAction: (TripMapUiAction) -> Unit) {
    val markers = uiState.markers
    val cameraPositionState = rememberCameraPositionState {
        position = if (markers.isNotEmpty()) {
            val first = markers.first().geo!!
            CameraPosition.fromLatLngZoom(LatLng(first.latitude, first.longitude), DEFAULT_ZOOM)
        } else {
            CameraPosition.fromLatLngZoom(LatLng(0.0, 0.0), 1f)
        }
    }
    androidx.compose.runtime.LaunchedEffect(markers.map { it.id }) {
        if (markers.size > 1) {
            val bounds = LatLngBounds.builder().apply {
                markers.forEach { marker ->
                    val geo = marker.geo!!
                    include(LatLng(geo.latitude, geo.longitude))
                }
            }.build()
            runCatching { cameraPositionState.move(com.google.android.gms.maps.CameraUpdateFactory.newLatLngBounds(bounds, BOUNDS_PADDING_PX)) }
        }
    }
    GoogleMap(modifier = Modifier.fillMaxSize(), cameraPositionState = cameraPositionState) {
        markers.forEach { item ->
            val geo = item.geo ?: return@forEach
            val markerState = remember(item.id, geo) { MarkerState(position = LatLng(geo.latitude, geo.longitude)) }
            Marker(
                state = markerState,
                title = item.title,
                snippet = item.startTime,
                onClick = {
                    onAction(TripMapUiAction.ItemSelected(item.id))
                    true
                },
            )
        }
    }
}

@Composable
private fun SelectedItemCard(item: TripItem, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = item.title, style = MaterialTheme.typography.titleMedium)
            if (!item.venueName.isNullOrBlank()) {
                Text(text = item.venueName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(text = item.startTime ?: "Time TBD", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ItemListFallback(items: List<TripItem>) {
    if (items.isEmpty()) {
        EmptyState(title = "No items on this day", description = "Add an item to see it here.", icon = LocalBuzzIcons.EmptyInbox)
        return
    }
    LazyColumn {
        items(items = items, key = { it.id }) { item ->
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = LocalBuzzDimens.space16, vertical = LocalBuzzDimens.space4)) {
                Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
                    Text(text = item.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (item.geo != null) (item.venueName ?: "Location set") else "Location unknown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MapSetupRequired() {
    EmptyState(
        title = "Map setup required",
        description = "This build doesn't have a Google Maps API key configured yet. Use the list view to see your itinerary's locations in the meantime.",
        icon = LocalBuzzIcons.Distance,
    )
}

private const val DEFAULT_ZOOM = 12f
private const val BOUNDS_PADDING_PX = 100

@Preview(showBackground = true)
@Composable
private fun TripMapScreenPreview() {
    LocalBuzzTheme {
        TripMapScreen(uiState = TripMapUiState(isLoading = false), onAction = {}, onNavigateBack = {})
    }
}
