package com.localbuzz.app.feature.admin.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

@Composable
fun ConfigRoute(
    onNavigateBack: () -> Unit,
    viewModel: ConfigViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = { LocalBuzzTopBar(title = "Configuration", onNavigateBack = onNavigateBack) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalBuzzDimens.space16),
            verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space12),
        ) {
            val snapshot = uiState.snapshot
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Maintenance mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Blocks non-admin access to the app when enabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = snapshot?.maintenanceEnabled ?: false,
                    onCheckedChange = { viewModel.setMaintenanceEnabled(it) },
                    enabled = !uiState.isSubmitting,
                )
            }
            uiState.resultMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            uiState.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (snapshot != null) {
                Text("Current effective values", style = MaterialTheme.typography.titleSmall)
                ConfigRow("Maintenance message", snapshot.maintenanceMessage)
                ConfigRow("Minimum supported version", snapshot.minimumSupportedVersion)
                ConfigRow("Recommended version", snapshot.recommendedVersion)
                ConfigRow("Free discovery quota", snapshot.freeDiscoveryQuota.toString())
                ConfigRow("Pro discovery quota", snapshot.proDiscoveryQuota.toString())
                ConfigRow("Free optimization quota", snapshot.freeOptimizationQuota.toString())
                ConfigRow("Pro optimization quota", snapshot.proOptimizationQuota.toString())
                ConfigRow("Buzz slow mode (seconds)", snapshot.buzzSlowModeSeconds.toString())
                ConfigRow("Buzz message max length", snapshot.buzzMessageLength.toString())
                ConfigRow("Maximum search radius", snapshot.maximumSearchRadius.toString())
                ConfigRow("Search radius options", snapshot.searchRadiusOptions.joinToString(", "))
                ConfigRow("Sponsored frequency", snapshot.sponsoredFrequency.toString())
                ConfigRow("Weekend recommendation frequency", snapshot.weekendRecommendationFrequency.toString())
                ConfigRow("Buzz enabled", snapshot.featureBuzzEnabled.toString())
                ConfigRow("Gemini discovery enabled", snapshot.featureGeminiDiscoveryEnabled.toString())
                ConfigRow("Gemini optimization enabled", snapshot.featureGeminiOptimizationEnabled.toString())
                ConfigRow("Business registration enabled", snapshot.featureBusinessRegistrationEnabled.toString())
            }
        }
    }
}

@Composable
private fun ConfigRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}
