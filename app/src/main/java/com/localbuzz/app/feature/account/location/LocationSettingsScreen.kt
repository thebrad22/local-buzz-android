package com.localbuzz.app.feature.account.location

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ConfirmationDialog
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.domain.model.LocationPermissionState

@Composable
fun LocationSettingsRoute(
    onNavigateBack: () -> Unit,
    viewModel: LocationSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LocationSettingsScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun LocationSettingsScreen(
    uiState: LocationSettingsUiState,
    onAction: (LocationSettingsUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        when {
            fineGranted -> {
                onAction(LocationSettingsUiAction.LocationPermissionResult(LocationPermissionState.GRANTED_PRECISE))
                onAction(LocationSettingsUiAction.UseCurrentLocationTapped)
            }
            coarseGranted -> {
                onAction(LocationSettingsUiAction.LocationPermissionResult(LocationPermissionState.GRANTED_APPROXIMATE))
                onAction(LocationSettingsUiAction.UseCurrentLocationTapped)
            }
            else -> {
                val activity = context as? Activity
                val canAskAgain = activity != null &&
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
                onAction(
                    LocationSettingsUiAction.LocationPermissionResult(
                        if (canAskAgain) LocationPermissionState.DENIED else LocationPermissionState.DENIED_PERMANENTLY,
                    ),
                )
            }
        }
    }

    Scaffold(onNavigateBack, uiState) { padding ->
        if (uiState.isLoading) {
            LoadingScreen(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(text = "Default location", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(LocalBuzzDimens.space8))
            Text(
                text = uiState.defaultLocationLabel ?: "No default location set",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (uiState.defaultLocationLabel != null) {
                TextButton(onClick = { onAction(LocationSettingsUiAction.ClearDefaultLocationRequested) }) {
                    Text("Clear default location")
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            when (uiState.locationPermissionState) {
                LocationPermissionState.DENIED_PERMANENTLY -> {
                    Text(
                        text = "Location access is off for LocalBuzz. Turn it on in Settings, or search below instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }) { Text("Open Settings") }
                }
                else -> {
                    PrimaryButton(
                        text = "Use current location",
                        icon = Icons.Filled.MyLocation,
                        isLoading = uiState.isFetchingDeviceLocation,
                        fullWidth = false,
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            HorizontalDivider()
            Spacer(Modifier.height(LocalBuzzDimens.space16))

            LocalBuzzTextField(
                value = uiState.locationQuery,
                onValueChange = { onAction(LocationSettingsUiAction.LocationQueryChanged(it)) },
                label = "Search city or ZIP",
                leadingIcon = Icons.Filled.LocationOn,
            )
            if (uiState.isSearchingLocation) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else if (uiState.locationSearchResults.isNotEmpty()) {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                    items(uiState.locationSearchResults, key = { it.label + it.geohash }) { result ->
                        ListItem(
                            headlineContent = { Text(result.label) },
                            modifier = Modifier.fillMaxWidth().clickable {
                                onAction(LocationSettingsUiAction.LocationSearchResultSelected(result))
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space8))
            if (uiState.showManualLocationEntry) {
                ManualLocationEntry(uiState, onAction)
            } else {
                TextButton(onClick = { onAction(LocationSettingsUiAction.ShowManualLocationEntry) }) {
                    Text("Enter location manually")
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Text(text = "Search radius: ${uiState.searchRadiusMiles} miles", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = uiState.searchRadiusMiles.toFloat(),
                onValueChange = { onAction(LocationSettingsUiAction.RadiusChanged(it.toInt())) },
                valueRange = 1f..100f,
            )

            Spacer(Modifier.height(LocalBuzzDimens.space24))
            Row {
                Text(text = "Recent locations", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (uiState.recentLocationLabels.isNotEmpty()) {
                    TextButton(onClick = { onAction(LocationSettingsUiAction.ClearHistoryRequested) }) { Text("Clear") }
                }
            }
            if (uiState.recentLocationLabels.isEmpty()) {
                Text(
                    text = "No recent locations yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                uiState.recentLocationLabels.forEach { label ->
                    ListItem(headlineContent = { Text(label) })
                }
            }
        }
    }

    if (uiState.showClearDefaultConfirmation) {
        ConfirmationDialog(
            title = "Clear default location?",
            text = "You'll need to set a new default location for onboarding-derived recommendations.",
            confirmLabel = "Clear",
            isDestructive = true,
            onConfirm = { onAction(LocationSettingsUiAction.ClearDefaultLocationConfirmed) },
            onDismiss = { onAction(LocationSettingsUiAction.ClearDefaultLocationDismissed) },
        )
    }
    if (uiState.showClearHistoryConfirmation) {
        ConfirmationDialog(
            title = "Clear recent locations?",
            text = "This removes your recent-location history. Your default location is not affected.",
            confirmLabel = "Clear",
            isDestructive = true,
            onConfirm = { onAction(LocationSettingsUiAction.ClearHistoryConfirmed) },
            onDismiss = { onAction(LocationSettingsUiAction.ClearHistoryDismissed) },
        )
    }
}

@Composable
private fun Scaffold(
    onNavigateBack: () -> Unit,
    uiState: LocationSettingsUiState,
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    androidx.compose.material3.Scaffold(
        topBar = { LocalBuzzTopBar(title = "Location and radius", onNavigateBack = onNavigateBack) },
        content = content,
    )
}

@Composable
private fun ManualLocationEntry(uiState: LocationSettingsUiState, onAction: (LocationSettingsUiAction) -> Unit) {
    Column {
        LocalBuzzTextField(value = uiState.manualCity, onValueChange = { onAction(LocationSettingsUiAction.ManualCityChanged(it)) }, label = "City")
        LocalBuzzTextField(value = uiState.manualState, onValueChange = { onAction(LocationSettingsUiAction.ManualStateChanged(it)) }, label = "State or region")
        LocalBuzzTextField(value = uiState.manualCountry, onValueChange = { onAction(LocationSettingsUiAction.ManualCountryChanged(it)) }, label = "Country")
        LocalBuzzTextField(value = uiState.manualPostalCode, onValueChange = { onAction(LocationSettingsUiAction.ManualPostalCodeChanged(it)) }, label = "ZIP / postal code (optional)")
        PrimaryButton(text = "Use this location", onClick = { onAction(LocationSettingsUiAction.SubmitManualLocation) }, fullWidth = false)
    }
}

@Preview(showBackground = true)
@Composable
private fun LocationSettingsScreenPreview() {
    LocalBuzzTheme {
        LocationSettingsScreen(
            uiState = LocationSettingsUiState(isLoading = false, defaultLocationLabel = "Denver, CO"),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
