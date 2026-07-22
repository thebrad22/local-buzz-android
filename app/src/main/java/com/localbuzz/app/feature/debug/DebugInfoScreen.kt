package com.localbuzz.app.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.FilterChipOption
import com.localbuzz.app.core.designsystem.component.FilterChipRow
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.component.PrimaryButton
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens
import com.localbuzz.app.core.designsystem.theme.LocalBuzzTheme
import com.localbuzz.app.core.firebase.FirebaseHealthCheckResult
import com.localbuzz.app.core.navigation.AppStartDestination

@Composable
fun DebugInfoRoute(
    onNavigateBack: () -> Unit,
    viewModel: DebugInfoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DebugInfoScreen(uiState = uiState, onAction = viewModel::onAction, onNavigateBack = onNavigateBack)
}

@Composable
private fun DebugInfoScreen(
    uiState: DebugInfoUiState,
    onAction: (DebugInfoUiAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = { LocalBuzzTopBar(title = "Debug info", onNavigateBack = onNavigateBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
        ) {
            item { InfoRow("App version", "${uiState.versionName} (${uiState.versionCode})") }
            item { InfoRow("Build type", uiState.buildType) }
            item { InfoRow("Application ID", uiState.applicationId) }
            item { InfoRow("Android SDK", "API ${uiState.androidSdkInt} (${uiState.androidRelease})") }
            item { InfoRow("Emulator (best guess)", if (uiState.isLikelyEmulator) "Yes" else "No") }
            item { HorizontalDivider() }
            item {
                InfoRow(
                    "google-services.json",
                    if (uiState.isGoogleServicesConfigured) "Present" else "Not present",
                )
            }
            item {
                InfoRow(
                    "Firebase initialized",
                    if (uiState.isFirebaseInitialized) "Yes" else "No",
                )
            }
            item {
                InfoRow(
                    "RevenueCat billing",
                    if (uiState.isBillingConfigured) "Configured" else "Not configured",
                )
            }
            item { HorizontalDivider() }
            item {
                Text(
                    text = "Firebase connection",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = LocalBuzzDimens.space8),
                )
            }
            item {
                PrimaryButton(
                    text = "Test Firebase Connection",
                    onClick = { onAction(DebugInfoUiAction.TestFirebaseConnection) },
                    isLoading = uiState.healthCheckResult is FirebaseHealthCheckResult.Loading,
                    enabled = uiState.healthCheckResult !is FirebaseHealthCheckResult.Loading,
                )
            }
            item { HealthCheckResultCard(uiState.healthCheckResult) }
            item { HorizontalDivider() }
            item {
                Text(
                    text = "App-start override (applies on next cold start)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = LocalBuzzDimens.space8),
                )
            }
            item {
                FilterChipRow(
                    options = listOf(
                        FilterChipOption("auth", "Authentication"),
                        FilterChipOption("verify_email", "Verify Email"),
                        FilterChipOption("onboarding", "Onboarding"),
                        FilterChipOption("main", "Main"),
                        FilterChipOption("account_status", "Account Status"),
                        FilterChipOption("deletion_pending", "Deletion Pending"),
                    ),
                    selectedIds = setOfNotNull(
                        when (uiState.startDestinationOverride) {
                            AppStartDestination.AUTHENTICATION -> "auth"
                            AppStartDestination.VERIFY_EMAIL -> "verify_email"
                            AppStartDestination.ONBOARDING -> "onboarding"
                            AppStartDestination.MAIN -> "main"
                            AppStartDestination.ACCOUNT_STATUS -> "account_status"
                            AppStartDestination.DELETION_PENDING -> "deletion_pending"
                            null -> null
                        },
                    ),
                    onToggle = { option ->
                        val destination = when (option.id) {
                            "auth" -> AppStartDestination.AUTHENTICATION
                            "verify_email" -> AppStartDestination.VERIFY_EMAIL
                            "onboarding" -> AppStartDestination.ONBOARDING
                            "main" -> AppStartDestination.MAIN
                            "account_status" -> AppStartDestination.ACCOUNT_STATUS
                            "deletion_pending" -> AppStartDestination.DELETION_PENDING
                            else -> null
                        }
                        val newValue = if (uiState.startDestinationOverride == destination) null else destination
                        onAction(DebugInfoUiAction.OverrideStartDestination(newValue))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Renders the manual health-check result. Never surfaces raw exception
 * messages/stack traces — only the short, safe strings
 * [com.localbuzz.app.core.firebase.FirebaseHealthCheckResult] itself
 * carries.
 */
@Composable
private fun HealthCheckResultCard(result: FirebaseHealthCheckResult?) {
    when (result) {
        null, is FirebaseHealthCheckResult.Loading -> Unit
        is FirebaseHealthCheckResult.NotConfigured -> {
            Text(
                text = "Firebase is not configured (no google-services.json).",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        is FirebaseHealthCheckResult.Unavailable -> {
            Text(
                text = "Firebase is configured but failed to initialize.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        is FirebaseHealthCheckResult.NetworkError -> {
            Text(text = result.message, style = MaterialTheme.typography.bodyMedium)
        }
        is FirebaseHealthCheckResult.BackendError -> {
            Text(text = result.message, style = MaterialTheme.typography.bodyMedium)
        }
        is FirebaseHealthCheckResult.Healthy -> {
            Column {
                InfoRow("Environment", result.response.environment)
                InfoRow("Backend version", result.response.version)
                InfoRow("Server time", result.response.serverTime)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview(showBackground = true)
@Composable
private fun DebugInfoScreenPreview() {
    LocalBuzzTheme {
        DebugInfoScreen(
            uiState = DebugInfoUiState(
                versionName = "0.1.0-chunk1",
                versionCode = 1,
                buildType = "debug",
                applicationId = "com.localbuzz.app.debug",
                androidSdkInt = 36,
                androidRelease = "16",
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
