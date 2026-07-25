package com.localbuzz.app.feature.admin.metrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.theme.LocalBuzzDimens

@Composable
fun MetricsRoute(
    onNavigateBack: () -> Unit,
    viewModel: MetricsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorMessage = uiState.errorMessage
    Scaffold(topBar = { LocalBuzzTopBar(title = "Operational metrics", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            errorMessage != null -> ErrorState(
                message = errorMessage,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val metrics = uiState.metrics ?: return@Scaffold
                Column(
                    modifier = Modifier.padding(padding).fillMaxSize().padding(LocalBuzzDimens.space16),
                    verticalArrangement = Arrangement.spacedBy(LocalBuzzDimens.space8),
                ) {
                    Text("Last ${metrics.windowDays} days", style = MaterialTheme.typography.titleSmall)
                    MetricRow("New accounts", metrics.newAccounts.toString())
                    MetricRow("Published events", metrics.publishedEvents.toString())
                    MetricRow("Published specials", metrics.publishedSpecials.toString())
                    MetricRow("Active businesses", metrics.activeBusinesses.toString())
                    MetricRow("Trips created", metrics.tripsCreated.toString())
                    MetricRow("Buzz messages sent", metrics.buzzMessagesSent.toString())
                    MetricRow("Reports filed", metrics.reportsFiled.toString())
                    MetricRow("Verification backlog", metrics.verificationBacklog.toString())
                    MetricRow("Push delivery failure rate", metrics.pushDeliveryFailureRate?.toString() ?: "Not available")
                    MetricRow("Function error rate", metrics.functionErrorRate?.toString() ?: "Not available")
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.titleMedium)
    }
}
