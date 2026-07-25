package com.localbuzz.app.feature.onboarding

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.localbuzz.app.core.designsystem.component.LocalBuzzTextField
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.component.SecondaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.domain.model.LocationPermissionState

/** No real location permission/geocoding placeholder anymore — real device
 * location, search, and manual entry, per APP_SPEC.md. */
@Composable
fun LocationScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        when {
            fineGranted -> {
                onAction(OnboardingUiAction.LocationPermissionResult(LocationPermissionState.GRANTED_PRECISE))
                onAction(OnboardingUiAction.UseCurrentLocationTapped)
            }
            coarseGranted -> {
                onAction(OnboardingUiAction.LocationPermissionResult(LocationPermissionState.GRANTED_APPROXIMATE))
                onAction(OnboardingUiAction.UseCurrentLocationTapped)
            }
            else -> {
                val activity = context as? Activity
                val canAskAgain = activity != null &&
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                    )
                onAction(
                    OnboardingUiAction.LocationPermissionResult(
                        if (canAskAgain) LocationPermissionState.DENIED else LocationPermissionState.DENIED_PERMANENTLY,
                    ),
                )
            }
        }
    }

    OnboardingStepScaffold(
        step = OnboardingStep.LOCATION,
        title = "Where are you exploring from?",
        subtitle = "This powers everything nearby. We only ever use an approximate area — never your exact address.",
        onBack = onBack,
        onContinue = onContinue,
        continueEnabled = uiState.canContinue,
    ) {
        Column {
            uiState.locationSelection?.let { selection ->
                Row {
                    Icon(imageVector = Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(LocalBuzzDimens.space8))
                    Text(text = selection.label, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(LocalBuzzDimens.space16))
            }

            when (uiState.locationPermissionState) {
                LocationPermissionState.DENIED_PERMANENTLY -> {
                    Text(
                        text = "Location access is off for LocalBuzz. Turn it on in Settings, or search below instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }) { Text("Open Settings") }
                }
                else -> {
                    PrimaryButton(
                        text = "Use current location",
                        icon = Icons.Filled.MyLocation,
                        isLoading = uiState.isFetchingDeviceLocation,
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                            )
                        },
                        fullWidth = false,
                    )
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            HorizontalDivider()
            Spacer(Modifier.height(LocalBuzzDimens.space16))

            LocalBuzzTextField(
                value = uiState.locationQuery,
                onValueChange = { onAction(OnboardingUiAction.LocationQueryChanged(it)) },
                label = "City or ZIP code",
                placeholder = "e.g. Austin, TX",
                leadingIcon = Icons.Filled.LocationOn,
            )

            if (uiState.isSearchingLocation) {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else if (uiState.locationSearchResults.isNotEmpty()) {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(uiState.locationSearchResults, key = { it.label + it.geohash }) { result ->
                        ListItem(
                            headlineContent = { Text(result.label) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAction(OnboardingUiAction.LocationSearchResultSelected(result)) },
                        )
                    }
                }
            } else if (uiState.locationQuery.isNotBlank() && !uiState.isSearchingLocation) {
                Text(
                    text = "No matches yet — keep typing, or enter it manually below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            uiState.locationErrorMessage?.let {
                Spacer(Modifier.height(LocalBuzzDimens.space8))
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            if (uiState.showManualLocationEntry) {
                ManualLocationEntry(uiState, onAction)
            } else {
                TextButton(onClick = { onAction(OnboardingUiAction.ShowManualLocationEntry) }) {
                    Text("Enter location manually")
                }
            }

            Spacer(Modifier.height(LocalBuzzDimens.space16))
            SecondaryButton(
                text = "Set location later",
                onClick = { onAction(OnboardingUiAction.SetLocationLater) },
                fullWidth = false,
            )
        }
    }
}

@Composable
private fun ManualLocationEntry(uiState: OnboardingUiState, onAction: (OnboardingUiAction) -> Unit) {
    Column {
        LocalBuzzTextField(
            value = uiState.manualCity,
            onValueChange = { onAction(OnboardingUiAction.ManualCityChanged(it)) },
            label = "City",
        )
        LocalBuzzTextField(
            value = uiState.manualState,
            onValueChange = { onAction(OnboardingUiAction.ManualStateChanged(it)) },
            label = "State or region",
        )
        LocalBuzzTextField(
            value = uiState.manualCountry,
            onValueChange = { onAction(OnboardingUiAction.ManualCountryChanged(it)) },
            label = "Country",
        )
        LocalBuzzTextField(
            value = uiState.manualPostalCode,
            onValueChange = { onAction(OnboardingUiAction.ManualPostalCodeChanged(it)) },
            label = "ZIP / postal code (optional)",
        )
        PrimaryButton(
            text = "Use this location",
            onClick = { onAction(OnboardingUiAction.SubmitManualLocation) },
            fullWidth = false,
        )
    }
}
