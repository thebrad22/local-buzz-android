package com.localbuzz.app.feature.business.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.EmptyState
import com.localbuzz.app.core.designsystem.component.ErrorState
import com.localbuzz.app.core.designsystem.component.LoadingScreen
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.core.designsystem.icon.LocalBuzzIcons
import com.localbuzz.app.data.datasource.business.BusinessContentAnalyticsSummary

@Composable
fun BusinessAnalyticsScreen(
    onNavigateBack: () -> Unit,
    viewModel: BusinessAnalyticsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = { LocalBuzzTopBar(title = "Analytics", onNavigateBack = onNavigateBack) }) { padding ->
        when {
            uiState.isLoading -> LoadingScreen(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(
                message = "We couldn't load analytics — this may require a pending rules update (see INTEGRATION_REQUIREMENTS.md).",
                onRetry = { viewModel.onAction(BusinessAnalyticsAction.Retry) },
                modifier = Modifier.padding(padding),
            )
            uiState.rows.isEmpty() -> EmptyState(
                title = "No content yet",
                description = "Publish an event or special to start seeing analytics.",
                icon = LocalBuzzIcons.Business,
                modifier = Modifier.padding(padding).fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
            ) {
                items(uiState.rows, key = { "${it.entityType}_${it.entityId}" }) { row ->
                    AnalyticsCard(row)
                }
            }
        }
    }
}

@Composable
private fun AnalyticsCard(row: AnalyticsRow) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = row.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (row.entityType == AnalyticsEntityType.EVENT) "Event · last 30 days" else "Special · last 30 days",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val summary = row.summary
            if (summary == null) {
                Text(text = "Analytics unavailable.", style = MaterialTheme.typography.bodySmall)
            } else {
                MetricRow(summary)
            }
        }
    }
}

@Composable
private fun MetricRow(summary: BusinessContentAnalyticsSummary) {
    Column {
        Text(text = "Impressions/detail views: ${summary.detailViews}", style = MaterialTheme.typography.bodySmall)
        Text(text = "Saves: ${summary.saves}", style = MaterialTheme.typography.bodySmall)
        Text(text = "Shares: ${summary.shares}", style = MaterialTheme.typography.bodySmall)
        Text(text = "Directions: ${summary.directions}", style = MaterialTheme.typography.bodySmall)
        Text(text = "Ticket opens: ${summary.ticketOpens}", style = MaterialTheme.typography.bodySmall)
        Text(text = "Offer opens: ${summary.offerOpens}", style = MaterialTheme.typography.bodySmall)
    }
}
