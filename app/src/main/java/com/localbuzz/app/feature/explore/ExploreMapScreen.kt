package com.localbuzz.app.feature.explore

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List as ListIcon
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.OfflineBanner
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.R
import com.localbuzz.app.domain.usecase.explore.ExploreMapMarker
import com.localbuzz.app.domain.usecase.explore.ExploreResultType
import com.localbuzz.app.feature.home.model.FeedItem

@Composable
fun ExploreMapRoute(
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreMapScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onOpenEvent = onOpenEvent,
        onOpenSpecial = onOpenSpecial,
        onOpenBusiness = onOpenBusiness,
    )
}

@Composable
private fun ExploreMapScreen(
    uiState: ExploreUiState,
    onAction: (ExploreUiAction) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
) {
    val context = LocalContext.current
    val mapsConfigured = remember { MapsAvailability.isConfigured(context) }

    Scaffold(
        topBar = {
            LocalBuzzTopBar(
                title = stringResource(R.string.explore_map_title),
                onNavigateBack = onNavigateBack,
                actions = {
                    TextButton(onClick = { onAction(ExploreUiAction.DisplayModeChanged(ExploreDisplayMode.LIST)) }) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ListIcon, contentDescription = null)
                        Text(" " + stringResource(R.string.explore_map_switch_to_list))
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (uiState.offlineState == ExploreOfflineState.OFFLINE_NO_CACHE) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OfflineBanner(stringResource(R.string.explore_offline_map))
                }
            }
            when {
                !mapsConfigured -> MapSetupRequiredState(onSwitchToList = { onAction(ExploreUiAction.DisplayModeChanged(ExploreDisplayMode.LIST)) })
                uiState.resultsStatus is ExploreResultsStatus.InitialLoading ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> {
                    val items = (uiState.resultsStatus as? ExploreResultsStatus.Content)?.items.orEmpty()
                    val markers = remember(items) { items.toMapMarkers() }
                    ExploreGoogleMap(
                        markers = markers,
                        onMarkerClick = { onAction(ExploreUiAction.MarkerSelected(it)) },
                        onSearchThisArea = { lat, lng -> onAction(ExploreUiAction.SearchThisArea(lat, lng)) },
                    )
                    if (markers.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.explore_map_empty_title),
                            description = stringResource(R.string.explore_map_empty_description),
                            modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
                        )
                    }
                    val selectedItem = items.firstOrNull { it.feedItemId == uiState.selectedMapItemId }
                    if (selectedItem != null) {
                        SelectedResultCard(
                            item = selectedItem,
                            onViewDetails = {
                                when (selectedItem) {
                                    is FeedItem.EventItem -> onOpenEvent(selectedItem.event.id)
                                    is FeedItem.SpecialItem -> onOpenSpecial(selectedItem.special.id)
                                    is FeedItem.BusinessItem -> onOpenBusiness(selectedItem.business.id)
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(LocalBuzzDimens.space16),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreGoogleMap(
    markers: List<ExploreMapMarker>,
    onMarkerClick: (String?) -> Unit,
    onSearchThisArea: (Double, Double) -> Unit,
) {
    val initialTarget = markers.firstOrNull()?.position
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            initialTarget?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(0.0, 0.0),
            if (initialTarget != null) DEFAULT_ZOOM else WORLD_ZOOM,
        )
    }
    var hasMovedFromInitial by remember { mutableStateOf(false) }

    LaunchedEffect(initialTarget) {
        initialTarget?.let {
            cameraPositionState.position = CameraPosition.fromLatLngZoom(LatLng(it.latitude, it.longitude), DEFAULT_ZOOM)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            onMapClick = { onMarkerClick(null) },
        ) {
            markers.forEach { marker ->
                key(marker.id) {
                    val markerState = remember { MarkerState(position = LatLng(marker.position.latitude, marker.position.longitude)) }
                    Marker(
                        state = markerState,
                        title = marker.title,
                        icon = BitmapDescriptorFactory.defaultMarker(marker.type.hueColor()),
                        onClick = {
                            onMarkerClick(marker.id)
                            true
                        },
                    )
                }
            }
        }
        LaunchedEffect(cameraPositionState.isMoving) {
            if (!cameraPositionState.isMoving) hasMovedFromInitial = true
        }
        Column(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = LocalBuzzDimens.space12),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasMovedFromInitial) {
                Card {
                    TextButton(onClick = {
                        val target = cameraPositionState.position.target
                        onSearchThisArea(target.latitude, target.longitude)
                        hasMovedFromInitial = false
                    }) { Text(stringResource(R.string.explore_map_search_this_area)) }
                }
            }
        }
        SmallFloatingActionButton(
            onClick = {
                initialTarget?.let {
                    cameraPositionState.position = CameraPosition.fromLatLngZoom(LatLng(it.latitude, it.longitude), DEFAULT_ZOOM)
                }
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(LocalBuzzDimens.space16),
        ) {
            Icon(imageVector = Icons.Filled.MyLocation, contentDescription = stringResource(R.string.explore_map_recenter))
        }
    }
}

private fun ExploreResultType.hueColor(): Float = when (this) {
    ExploreResultType.EVENTS -> BitmapDescriptorFactory.HUE_AZURE
    ExploreResultType.SPECIALS -> BitmapDescriptorFactory.HUE_ORANGE
    ExploreResultType.BUSINESSES -> BitmapDescriptorFactory.HUE_VIOLET
}

@Composable
private fun SelectedResultCard(item: FeedItem, onViewDetails: () -> Unit, modifier: Modifier = Modifier) {
    val title = when (item) {
        is FeedItem.EventItem -> item.event.title
        is FeedItem.SpecialItem -> item.special.title
        is FeedItem.BusinessItem -> item.business.name
    }
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalBuzzDimens.space16)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${"%.1f".format(item.distanceMiles)} mi away",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onViewDetails, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.explore_map_view_details))
            }
        }
    }
}

@Composable
private fun MapSetupRequiredState(onSwitchToList: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.explore_map_setup_required_title),
        description = stringResource(R.string.explore_map_setup_required_description),
        primaryActionLabel = stringResource(R.string.explore_map_switch_to_list_action),
        onPrimaryAction = onSwitchToList,
        modifier = Modifier.fillMaxSize().padding(LocalBuzzDimens.space16),
    )
}

private const val DEFAULT_ZOOM = 12f
private const val WORLD_ZOOM = 2f

@Preview
@Composable
private fun ExploreMapScreenPreview() {
    LocalBuzzTheme {
        ExploreMapScreen(
            uiState = ExploreUiState(),
            onAction = {},
            onNavigateBack = {},
            onOpenEvent = {},
            onOpenSpecial = {},
            onOpenBusiness = {},
        )
    }
}
